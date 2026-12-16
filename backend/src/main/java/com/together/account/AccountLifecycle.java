package com.together.account;

import com.together.config.EmailSettings;
import com.together.shared.RequestLimits;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static com.together.account.AccountLifecycleApi.Purpose.*;

@Service
public class AccountLifecycle {
    private final AccountLifecycleRepository lifecycle;
    private final AccountRepository accounts;
    private final EmailSettings settings;
    private final RequestLimits limits;
    private final PasswordEncoder encoder;
    private final ApplicationEventPublisher events;

    AccountLifecycle(AccountLifecycleRepository lifecycle, AccountRepository accounts, EmailSettings settings,
            RequestLimits limits, PasswordEncoder encoder, ApplicationEventPublisher events) {
        this.lifecycle = lifecycle;
        this.accounts = accounts;
        this.settings = settings;
        this.limits = limits;
        this.encoder = encoder;
        this.events = events;
    }

    public void requireSocialAccess(UUID user) {
        if (settings.required() && !current(user).verified()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Verify your email before meeting people.");
        }
    }

    AccountLifecycleApi.Status status(UUID user) {
        return new AccountLifecycleApi.Status(settings.enabled(), settings.required(), current(user).verified());
    }

    @Transactional
    void sendVerification(UUID user) {
        requireMail();
        limits.check("verify:" + user, 4, Duration.ofHours(1));
        if (!lifecycle.lock(user)) throw unusable();
        var account = current(user);
        if (!account.verified()) issue(account, VERIFY, Duration.ofHours(8));
    }

    @Transactional
    void verify(String token) {
        lifecycle.verify(consume(token, VERIFY));
    }

    @Transactional
    void forgot(String value, String ip) {
        String email = value.strip().toLowerCase(Locale.ROOT);
        limits.check("forgot-ip:" + ip, 40, Duration.ofHours(1));
        try {
            limits.check("forgot-email:" + email, 3, Duration.ofHours(1));
        } catch (ResponseStatusException ex) {
            return;
        }
        if (!settings.enabled()) return;
        lifecycle.byEmail(email).ifPresent(account -> {
            if (lifecycle.lock(account.id())) issue(account, RESET, Duration.ofMinutes(30));
        });
    }

    @Transactional
    UUID reset(String token, String password) {
        validatePasswordBytes(password);
        UUID user = consume(token, RESET);
        lifecycle.setPassword(user, encoder.encode(password));
        return user;
    }

    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    AccountLifecycleApi.Export export(UUID user, long before) {
        limits.check("export:" + user, 120, Duration.ofHours(1));
        if (before <= 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid export cursor.");
        var account = current(user);
        var messages = lifecycle.exportMessages(user, before);
        return new AccountLifecycleApi.Export(accounts.profile(user), account.birthDate(),
                messages.subList(0, Math.min(messages.size(), 250)), messages.size() > 250 ? messages.get(249).id() : null);
    }

    @Transactional
    void delete(UUID user, String password) {
        limits.check("delete:" + user, 8, Duration.ofHours(1));
        if (!lifecycle.lock(user)) throw unusable();
        validatePasswordBytes(password);
        if (!encoder.matches(password, current(user).passwordHash())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "The password is incorrect.");
        }
        lifecycle.erase(user, encoder.encode(UUID.randomUUID().toString()));
    }

    private void issue(AccountLifecycleRepository.Identity account, AccountLifecycleApi.Purpose purpose, Duration ttl) {
        String token = SessionTokens.randomToken();
        lifecycle.putLink(account.id(), SessionTokens.digest(token), purpose, OffsetDateTime.now().plus(ttl));
        events.publishEvent(new AccountLinkMailer.Link(account.email(), token, purpose));
    }

    private UUID consume(String token, AccountLifecycleApi.Purpose purpose) {
        String digest = SessionTokens.digest(token);
        UUID user = lifecycle.linkAccount(digest, purpose).orElseThrow(AccountLifecycle::unusable);
        if (!lifecycle.lock(user) || !lifecycle.useLink(digest, purpose)) throw unusable();
        return user;
    }

    private AccountLifecycleRepository.Identity current(UUID user) {
        return lifecycle.active(user).orElseThrow(AccountLifecycle::unusable);
    }

    private void requireMail() {
        if (!settings.enabled()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Email delivery is unavailable.");
        }
    }

    private static void validatePasswordBytes(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Your password must fit in 72 UTF-8 bytes.");
        }
    }

    private static ResponseStatusException unusable() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "This account or link is unavailable.");
    }
}
