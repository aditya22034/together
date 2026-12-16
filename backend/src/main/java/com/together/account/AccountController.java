package com.together.account;

import com.together.config.AppSettings;
import com.together.shared.RequestLimits;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class AccountController {
    private final AccountService accounts;
    private final SessionTokens sessions;
    private final AppSettings settings;
    private final RequestLimits limits;

    AccountController(AccountService accounts, SessionTokens sessions, AppSettings settings, RequestLimits limits) {
        this.accounts = accounts;
        this.sessions = sessions;
        this.settings = settings;
        this.limits = limits;
    }

    @GetMapping("/auth/options")
    java.util.Map<String, Boolean> registrationOptions() {
        return java.util.Map.of("codeRequired", !settings.registrationCode().isBlank());
    }

    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    AccountApi.Profile register(@Valid @RequestBody AccountApi.Register input, HttpServletRequest request,
            HttpServletResponse response) {
        limits.check("register:" + request.getRemoteAddr(), 40, Duration.ofHours(1));
        if (!settings.registrationCode().isBlank() &&
                !java.security.MessageDigest.isEqual(settings.registrationCode().getBytes(java.nio.charset.StandardCharsets.UTF_8),
                        java.util.Objects.toString(input.registrationCode(), "").getBytes(java.nio.charset.StandardCharsets.UTF_8))) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.FORBIDDEN, "A valid registration code is required.");
        }
        var result = accounts.register(input);
        setCookies(response, result.tokens());
        return result.profile();
    }

    @PostMapping("/auth/login")
    AccountApi.Profile login(@Valid @RequestBody AccountApi.Login input, HttpServletRequest request,
            HttpServletResponse response) {
        limits.check("login:ip:" + request.getRemoteAddr(), 30, Duration.ofMinutes(10));
        limits.check("login:email:" + input.email().strip().toLowerCase(Locale.ROOT), 8, Duration.ofMinutes(10));
        var result = accounts.login(input);
        setCookies(response, result.tokens());
        return result.profile();
    }

    @PostMapping("/auth/refresh")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void refresh(@CookieValue(name = SessionTokens.REFRESH_COOKIE, required = false) String refresh,
            HttpServletRequest request, HttpServletResponse response) {
        limits.check("refresh:" + request.getRemoteAddr(), 120, Duration.ofMinutes(5));
        setCookies(response, sessions.rotate(refresh));
    }

    @PostMapping("/auth/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@CookieValue(name = SessionTokens.REFRESH_COOKIE, required = false) String refresh,
            HttpServletResponse response) {
        sessions.revoke(refresh);
        cookie(response, SessionTokens.ACCESS_COOKIE, "", "/", Duration.ZERO);
        cookie(response, SessionTokens.REFRESH_COOKIE, "", "/api/auth", Duration.ZERO);
    }

    @GetMapping("/me")
    AccountApi.Profile me(@AuthenticationPrincipal Jwt jwt) {
        return accounts.profile(UUID.fromString(jwt.getSubject()));
    }

    @PutMapping("/me")
    AccountApi.Profile update(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AccountApi.ProfileUpdate input) {
        return accounts.update(UUID.fromString(jwt.getSubject()), input);
    }

    private void setCookies(HttpServletResponse response, SessionTokens.Tokens tokens) {
        cookie(response, SessionTokens.ACCESS_COOKIE, tokens.access(), "/", tokens.accessTtl());
        cookie(response, SessionTokens.REFRESH_COOKIE, tokens.refresh(), "/api/auth", tokens.refreshTtl());
    }

    private void cookie(HttpServletResponse response, String name, String value, String path, Duration ttl) {
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(name, value)
                .path(path).httpOnly(true).secure(settings.secureCookies()).sameSite("Strict").maxAge(ttl).build().toString());
    }
}
