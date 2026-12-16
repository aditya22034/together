package com.together.account;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class AccountService {
    private final AccountRepository accounts;
    private final SessionTokens sessions;
    private final PasswordEncoder passwords;
    private final String timingHash;

    AccountService(AccountRepository accounts, SessionTokens sessions, PasswordEncoder passwords) {
        this.accounts = accounts;
        this.sessions = sessions;
        this.passwords = passwords;
        this.timingHash = passwords.encode(UUID.randomUUID().toString());
    }

    @Transactional
    Authenticated register(AccountApi.Register input) {
        if (input.birthDate().isAfter(LocalDate.now(ZoneId.of("Asia/Kolkata")).minusYears(18))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You must be at least 18 to join.");
        }
        if (bytes(input.password()) > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Your password must fit in 72 UTF-8 bytes.");
        }
        UUID id = UUID.randomUUID();
        int created = accounts.insert(id, email(input.email()), passwords.encode(input.password()),
                input.name().strip(), input.birthDate());
        if (created == 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account already uses this email.");
        }
        return new Authenticated(accounts.profile(id), sessions.issue(id));
    }

    @Transactional
    Authenticated login(AccountApi.Login input) {
        var account = accounts.credentials(email(input.email()));
        if (bytes(input.password()) > 72 || !passwords.matches(input.password(),
                account.map(AccountRepository.Credentials::passwordHash).orElse(timingHash)) || account.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Email or password is incorrect.");
        }
        var id = account.get().id();
        return new Authenticated(accounts.profile(id), sessions.issue(id));
    }

    AccountApi.Profile profile(UUID id) {
        return accounts.profile(id);
    }

    @Transactional
    AccountApi.Profile update(UUID id, AccountApi.ProfileUpdate input) {
        String avatar = input.avatarUrl() == null || input.avatarUrl().isBlank() ? null : input.avatarUrl().strip();
        if (avatar != null && !isHttps(avatar)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use an HTTPS avatar URL.");
        }
        accounts.update(id, input, avatar);
        return accounts.profile(id);
    }

    private static boolean isHttps(String value) {
        try {
            URI uri = URI.create(value);
            return "https".equals(uri.getScheme()) && uri.getHost() != null && uri.getRawUserInfo() == null;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private static int bytes(String value) {
        return value.getBytes(StandardCharsets.UTF_8).length;
    }

    private static String email(String value) {
        return value.strip().toLowerCase(Locale.ROOT);
    }

    record Authenticated(AccountApi.Profile profile, SessionTokens.Tokens tokens) {}
}
