package com.together.account;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
class SessionTokens {
    static final String ACCESS_COOKIE = "together_access";
    static final String REFRESH_COOKIE = "together_refresh";
    static final String ISSUER = "together";
    static final Duration ACCESS_TTL = Duration.ofMinutes(15);
    private static final Duration SESSION_TTL = Duration.ofDays(14);
    private static final SecureRandom RANDOM = new SecureRandom();
    private final SessionRepository sessions;
    private final JwtEncoder encoder;

    SessionTokens(SessionRepository sessions, JwtEncoder encoder) {
        this.sessions = sessions;
        this.encoder = encoder;
    }

    Tokens issue(UUID userId) {
        UUID sessionId = UUID.randomUUID();
        String refresh = randomToken();
        var expiresAt = OffsetDateTime.now(ZoneOffset.UTC).plus(SESSION_TTL);
        sessions.insert(sessionId, userId, digest(refresh), expiresAt);
        return signed(sessionId, userId, refresh, expiresAt.toInstant());
    }

    Tokens rotate(String current) {
        if (!validFormat(current)) {
            throw unauthorized();
        }
        String next = randomToken();
        var session = sessions.rotate(digest(current), digest(next)).orElseThrow(SessionTokens::unauthorized);
        return signed(session.id(), session.accountId(), next, session.expiresAt().toInstant());
    }

    void revoke(String refresh) {
        if (validFormat(refresh)) {
            sessions.deleteByRefreshHash(digest(refresh));
        }
    }

    private Tokens signed(UUID sessionId, UUID userId, String refresh, Instant deadline) {
        Instant now = Instant.now();
        Instant expiry = now.plus(ACCESS_TTL);
        if (deadline.isBefore(expiry)) {
            expiry = deadline;
        }
        var claims = JwtClaimsSet.builder().issuer(ISSUER).subject(userId.toString())
                .id(sessionId.toString()).issuedAt(now).expiresAt(expiry).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        String access = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new Tokens(access, refresh, Duration.between(now, expiry), Duration.between(now, deadline));
    }

    static String randomToken() {
        byte[] entropy = new byte[32];
        RANDOM.nextBytes(entropy);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(entropy);
    }

    private static boolean validFormat(String value) {
        return value != null && value.length() == 43;
    }

    static String digest(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static ResponseStatusException unauthorized() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "The session has expired.");
    }

    record Tokens(String access, String refresh, Duration accessTtl, Duration refreshTtl) {}
}
