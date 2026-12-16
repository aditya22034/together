package com.together.account;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Repository;

@Repository
public class SessionRepository {
    private final JdbcClient jdbc;

    public SessionRepository(JdbcClient jdbc) { this.jdbc = jdbc; }

    void insert(UUID id, UUID accountId, String hash, OffsetDateTime expiresAt) {
        jdbc.sql("""
                INSERT INTO account_sessions(id, account_id, refresh_hash, expires_at) VALUES (?, ?, ?, ?)
                """).params(id, accountId, hash, expiresAt).update();
    }

    Optional<Session> rotate(String previousHash, String nextHash) {
        return jdbc.sql("""
                UPDATE account_sessions s SET refresh_hash = ?
                FROM accounts a WHERE s.refresh_hash = ? AND s.expires_at > now()
                    AND a.id = s.account_id AND a.suspended_at IS NULL
                RETURNING s.id, s.account_id, s.expires_at
                """).params(nextHash, previousHash).query(Session.class).optional();
    }

    public boolean active(UUID sessionId, UUID accountId) {
        return jdbc.sql("""
                SELECT EXISTS (
                    SELECT 1 FROM account_sessions s JOIN accounts a ON a.id = s.account_id
                    WHERE s.id = ? AND a.id = ? AND s.expires_at > now() AND a.suspended_at IS NULL
                )
                """).params(sessionId, accountId).query(Boolean.class).single();
    }

    void deleteByRefreshHash(String hash) {
        jdbc.sql("DELETE FROM account_sessions WHERE refresh_hash = ?").param(hash).update();
    }

    @Scheduled(fixedDelay = 3_600_000)
    void deleteExpired() {
        jdbc.sql("DELETE FROM account_sessions WHERE expires_at <= now()").update();
    }

    record Session(UUID id, UUID accountId, OffsetDateTime expiresAt) {}
}
