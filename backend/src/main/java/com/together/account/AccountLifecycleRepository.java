package com.together.account;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Repository;

@Repository
class AccountLifecycleRepository {
    private final JdbcClient jdbc;
    AccountLifecycleRepository(JdbcClient jdbc) { this.jdbc = jdbc; }

    Optional<Identity> byEmail(String email) {
        return jdbc.sql("""
                SELECT id, email, password_hash, birth_date, email_verified_at IS NOT NULL AS verified FROM accounts
                WHERE email = ? AND suspended_at IS NULL AND deleted_at IS NULL
                """).param(email).query(Identity.class).optional();
    }

    Optional<Identity> active(UUID id) {
        return jdbc.sql("""
                SELECT id, email, password_hash, birth_date, email_verified_at IS NOT NULL AS verified FROM accounts
                WHERE id = ? AND suspended_at IS NULL AND deleted_at IS NULL
                """).param(id).query(Identity.class).optional();
    }

    boolean lock(UUID id) {
        return jdbc.sql("""
                SELECT id FROM accounts WHERE id = ? AND suspended_at IS NULL AND deleted_at IS NULL FOR UPDATE
                """).param(id).query(UUID.class).optional().isPresent();
    }

    void putLink(UUID user, String digest, AccountLifecycleApi.Purpose purpose, OffsetDateTime expiry) {
        jdbc.sql("""
                INSERT INTO account_links(digest, account_id, purpose, expires_at) VALUES (?, ?, ?, ?)
                ON CONFLICT(account_id, purpose) DO UPDATE SET digest = excluded.digest, expires_at = excluded.expires_at
                """).params(digest, user, purpose.name(), expiry).update();
    }

    Optional<UUID> linkAccount(String digest, AccountLifecycleApi.Purpose purpose) {
        return jdbc.sql("SELECT account_id FROM account_links WHERE digest = ? AND purpose = ? AND expires_at > now()")
                .params(digest, purpose.name()).query(UUID.class).optional();
    }

    boolean useLink(String digest, AccountLifecycleApi.Purpose purpose) {
        return jdbc.sql("DELETE FROM account_links WHERE digest = ? AND purpose = ? AND expires_at > now()")
                .params(digest, purpose.name()).update() == 1;
    }

    void verify(UUID user) {
        jdbc.sql("UPDATE accounts SET email_verified_at = now() WHERE id = ?").param(user).update();
    }

    void setPassword(UUID user, String hash) {
        jdbc.sql("UPDATE accounts SET password_hash = ? WHERE id = ?").params(hash, user).update();
        jdbc.sql("DELETE FROM account_sessions WHERE account_id = ?").param(user).update();
    }

    List<AccountLifecycleApi.OwnMessage> exportMessages(UUID user, long before) {
        return jdbc.sql("""
                SELECT m.id::text, r.title AS room_title, m.body, m.sent_at
                FROM messages m JOIN rooms r ON r.id = m.room_id
                WHERE m.author_id = ? AND m.id < ? ORDER BY m.id DESC LIMIT 251
                """).params(user, before).query(AccountLifecycleApi.OwnMessage.class).list();
    }

    void erase(UUID user, String discardedHash) {
        jdbc.sql("""
                UPDATE accounts SET deleted_at = now(), suspended_at = now(), email_verified_at = NULL,
                    email = id::text || '@deleted.together.invalid', display_name = 'Deleted member', birth_date = DATE '1900-01-01',
                    bio = '', avatar_url = NULL, interests = '', password_hash = ?, discoverable = false, is_moderator = false
                WHERE id = ?
                """).params(discardedHash, user).update();
        jdbc.sql("DELETE FROM account_sessions WHERE account_id = ?").param(user).update();
        jdbc.sql("DELETE FROM account_links WHERE account_id = ?").param(user).update();
        jdbc.sql("DELETE FROM quick_play WHERE account_id = ?").param(user).update();
        jdbc.sql("DELETE FROM connections WHERE sender_id = ? OR recipient_id = ?").params(user, user).update();
        jdbc.sql("DELETE FROM user_blocks WHERE blocker_id = ? OR blocked_id = ?").params(user, user).update();
        jdbc.sql("UPDATE rooms SET closed_at = now(), title = 'Deleted room' WHERE owner_id = ?").param(user).update();
        jdbc.sql("""
                UPDATE rooms r SET closed_at = now() WHERE r.closed_at IS NULL AND r.kind <> 'PRIVATE'
                  AND EXISTS (SELECT 1 FROM room_members m WHERE m.room_id = r.id AND m.account_id = ?)
                """).param(user).update();
        jdbc.sql("DELETE FROM room_members WHERE account_id = ?").param(user).update();
        jdbc.sql("DELETE FROM messages WHERE author_id = ?").param(user).update();
        jdbc.sql("DELETE FROM room_games WHERE first_player = ? OR second_player = ?").params(user, user).update();
        jdbc.sql("UPDATE user_reports SET detail = '' WHERE reporter_id = ?").param(user).update();
    }

    @Scheduled(fixedDelay = 3_600_000)
    void prune() { jdbc.sql("DELETE FROM account_links WHERE expires_at <= now()").update(); }

    record Identity(UUID id, String email, String passwordHash, LocalDate birthDate, boolean verified) {}
}
