package com.together.config;

import java.net.URI;
import java.util.Base64;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app")
public record AppSettings(String origin, String jwtSecret, boolean secureCookies, String iceUrls, String turnSecret, String registrationCode) {
    public AppSettings {
        var uri = URI.create(origin);
        if (uri.getHost() == null || uri.getRawUserInfo() != null || uri.getRawQuery() != null
                || uri.getRawFragment() != null || !uri.getRawPath().isEmpty()
                || !Set.of("http", "https").contains(uri.getScheme())) {
            throw new IllegalArgumentException("APP_ORIGIN must be an exact origin without a trailing slash");
        }
        if (secureCookies && !"https".equals(uri.getScheme())) {
            throw new IllegalArgumentException("Use an HTTPS APP_ORIGIN with SECURE_COOKIES=true");
        }
        if (!secureCookies && !Set.of("localhost", "127.0.0.1", "[::1]").contains(uri.getHost())) {
            throw new IllegalArgumentException("Insecure cookies are restricted to loopback");
        }
        if (Base64.getDecoder().decode(jwtSecret).length < 32) {
            throw new IllegalArgumentException("JWT_SECRET must decode to at least 32 bytes");
        }
        if (java.util.Arrays.stream(iceUrls.split(",")).map(String::strip)
                .anyMatch(url -> url.startsWith("turn:") || url.startsWith("turns:"))
                && (turnSecret == null || turnSecret.length() < 32)) {
            throw new IllegalArgumentException("TURN endpoints require a TURN_SECRET of at least 32 characters");
        }
    }
}
