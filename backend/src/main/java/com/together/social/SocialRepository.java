package com.together.social;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class SocialRepository {
    private final JdbcClient jdbc;
    SocialRepository(JdbcClient jdbc) { this.jdbc = jdbc; }

    void serialise() {
        jdbc.sql("SELECT 1 FROM pg_advisory_xact_lock(310118)").query(Integer.class).single();
    }

    boolean discoverable(UUID user) {
        return jdbc.sql("SELECT discoverable FROM accounts WHERE id = ?").param(user).query(Boolean.class).single();
    }

    void visibility(UUID user, boolean discoverable) {
        jdbc.sql("UPDATE accounts SET discoverable = ? WHERE id = ?")
                .params(discoverable, user).update();
    }

    List<SocialApi.Person> search(UUID user, String query, boolean verifiedOnly) {
        return jdbc.sql("""
                SELECT a.id, a.display_name AS name, a.bio, a.interests,
                    c.id AS connection_id, c.state, COALESCE(c.recipient_id = :user, false) AS incoming
                FROM accounts a
                LEFT JOIN connections c ON least(c.sender_id, c.recipient_id) = least(a.id, :user)
                                       AND greatest(c.sender_id, c.recipient_id) = greatest(a.id, :user)
                WHERE a.id <> :user AND a.discoverable AND a.suspended_at IS NULL AND a.deleted_at IS NULL
                  AND (NOT :verifiedOnly OR a.email_verified_at IS NOT NULL)
                  AND (strpos(lower(a.display_name), lower(:term)) > 0 OR
                       strpos(lower(a.interests), lower(:term)) > 0 OR :term = '')
                  AND NOT EXISTS (SELECT 1 FROM user_blocks b
                      WHERE (b.blocker_id = :user AND b.blocked_id = a.id)
                         OR (b.blocker_id = a.id AND b.blocked_id = :user))
                ORDER BY lower(a.display_name), a.id LIMIT 30
                """).param("user", user).param("term", query).param("verifiedOnly", verifiedOnly).query(SocialApi.Person.class).list();
    }

    boolean available(UUID user) {
        return jdbc.sql("""
                SELECT EXISTS(SELECT 1 FROM accounts WHERE id = ? AND suspended_at IS NULL AND deleted_at IS NULL)
                """).param(user).query(Boolean.class).single();
    }

    boolean metInQuickPlay(UUID user, UUID other) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM rooms r
                JOIN room_members a ON a.room_id = r.id AND a.account_id = ?
                JOIN room_members b ON b.room_id = r.id AND b.account_id = ?
                WHERE r.kind = 'QUICK_PLAY' AND r.closed_at IS NULL)
                """).params(user, other).query(Boolean.class).single();
    }

    boolean visible(UUID user) { return available(user) && discoverable(user); }

    Optional<Relation> relation(UUID user, UUID other) {
        return jdbc.sql("""
                SELECT id, sender_id, recipient_id, state FROM connections
                WHERE least(sender_id, recipient_id) = least(?, ?)
                  AND greatest(sender_id, recipient_id) = greatest(?, ?)
                """).params(user, other, user, other).query(Relation.class).optional();
    }

    void request(UUID user, UUID other) {
        jdbc.sql("INSERT INTO connections(id, sender_id, recipient_id, state) VALUES (?, ?, ?, 'PENDING')")
                .params(UUID.randomUUID(), user, other).update();
    }

    int decide(UUID user, UUID request, boolean accepted) {
        return jdbc.sql("""
                UPDATE connections SET state = ?, updated_at = now()
                WHERE id = ? AND recipient_id = ? AND state = 'PENDING'
                  AND EXISTS (SELECT 1 FROM accounts a WHERE a.id = sender_id AND a.suspended_at IS NULL AND a.deleted_at IS NULL)
                """).params(accepted ? "ACCEPTED" : "DECLINED", request, user).update();
    }

    List<SocialApi.Connection> connections(UUID user) {
        return jdbc.sql("""
                SELECT c.id, a.id AS person_id, a.display_name AS name, c.state, c.recipient_id = :user AS incoming, c.updated_at
                FROM connections c
                JOIN accounts a ON a.id = CASE WHEN c.sender_id = :user THEN c.recipient_id ELSE c.sender_id END
                WHERE (c.sender_id = :user OR c.recipient_id = :user) AND c.state IN ('PENDING','ACCEPTED')
                  AND a.suspended_at IS NULL AND a.deleted_at IS NULL
                ORDER BY c.updated_at DESC LIMIT 200
                """).param("user", user).query(SocialApi.Connection.class).list();
    }

    boolean blocked(UUID user, UUID other) {
        return jdbc.sql("""
                SELECT EXISTS(SELECT 1 FROM user_blocks WHERE
                 (blocker_id = ? AND blocked_id = ?) OR (blocker_id = ? AND blocked_id = ?))
                """).params(user, other, other, user).query(Boolean.class).single();
    }

    void block(UUID user, UUID other) {
        jdbc.sql("INSERT INTO user_blocks(blocker_id, blocked_id) VALUES (?, ?) ON CONFLICT DO NOTHING")
                .params(user, other).update();
        jdbc.sql("""
                DELETE FROM connections WHERE (sender_id = ? AND recipient_id = ?)
                    OR (sender_id = ? AND recipient_id = ?)
                """).params(user, other, other, user).update();
    }

    void unblock(UUID user, UUID other) {
        jdbc.sql("DELETE FROM user_blocks WHERE blocker_id = ? AND blocked_id = ?").params(user, other).update();
    }

    List<SocialApi.Blocked> blockedList(UUID user) {
        return jdbc.sql("""
                SELECT a.id, a.display_name AS name FROM user_blocks b JOIN accounts a ON a.id = b.blocked_id
                WHERE b.blocker_id = ? AND a.deleted_at IS NULL ORDER BY b.created_at DESC LIMIT 200
                """).param(user).query(SocialApi.Blocked.class).list();
    }

    Optional<UUID> friendsRoom(UUID user, UUID other) {
        return jdbc.sql("""
                SELECT r.id FROM rooms r JOIN room_members a ON a.room_id = r.id AND a.account_id = ?
                JOIN room_members b ON b.room_id = r.id AND b.account_id = ?
                WHERE r.kind = 'FRIENDS' AND r.closed_at IS NULL LIMIT 1
                """).params(user, other).query(UUID.class).optional();
    }

    void closePairedRooms(UUID user, UUID other) {
        jdbc.sql("""
                UPDATE rooms r SET closed_at = clock_timestamp()
                WHERE (r.closed_at IS NULL AND r.kind <> 'PRIVATE')
                  AND EXISTS (SELECT 1 FROM room_members WHERE room_id = r.id AND account_id = ?)
                  AND EXISTS (SELECT 1 FROM room_members WHERE room_id = r.id AND account_id = ?)
                """).params(user, other).update();
        jdbc.sql("""
                DELETE FROM room_members m USING rooms r WHERE r.id = m.room_id AND r.kind = 'PRIVATE' AND
                    ((r.owner_id = ? AND m.account_id = ?) OR (r.owner_id = ? AND m.account_id = ?))
                """).params(user, other, other, user).update();
    }

    Optional<UUID> matchedRoom(UUID user) {
        return jdbc.sql("""
                SELECT q.room_id FROM quick_play q JOIN rooms r ON r.id = q.room_id
                WHERE q.account_id = ? AND r.closed_at IS NULL
                """).param(user).query(UUID.class).optional();
    }

    void queue(UUID user) {
        jdbc.sql("""
                INSERT INTO quick_play(account_id, waiting_since, expires_at) VALUES (?, now(), now() + interval '45 seconds')
                ON CONFLICT(account_id) DO UPDATE SET
                   waiting_since = CASE WHEN quick_play.expires_at <= now() OR quick_play.room_id IS NOT NULL
                                        THEN now() ELSE quick_play.waiting_since END,
                   expires_at = now() + interval '45 seconds', room_id = NULL
                """).param(user).update();
    }

    Optional<UUID> waitingPeer(UUID user, boolean verifiedOnly) {
        return jdbc.sql("""
                SELECT q.account_id FROM quick_play q JOIN accounts a ON a.id = q.account_id
                WHERE q.room_id IS NULL AND q.expires_at > now() AND q.account_id <> :user
                  AND a.suspended_at IS NULL AND a.deleted_at IS NULL
                  AND (NOT :verifiedOnly OR a.email_verified_at IS NOT NULL)
                  AND NOT EXISTS (SELECT 1 FROM user_blocks b
                    WHERE (b.blocker_id = :user AND b.blocked_id = a.id) OR (b.blocked_id = :user AND b.blocker_id = a.id))
                ORDER BY q.waiting_since, q.account_id LIMIT 1
                """).param("user", user).param("verifiedOnly", verifiedOnly).query(UUID.class).optional();
    }

    void match(UUID user, UUID other, UUID room) {
        jdbc.sql("UPDATE quick_play SET room_id = ? WHERE account_id IN (?, ?)").params(room, user, other).update();
    }

    void cancelQueue(UUID user) {
        jdbc.sql("DELETE FROM quick_play WHERE account_id = ? AND room_id IS NULL").param(user).update();
    }

    void pruneQueue() {
        jdbc.sql("""
                DELETE FROM quick_play q WHERE expires_at < now() AND
                    (room_id IS NULL OR EXISTS (SELECT 1 FROM rooms r WHERE r.id = q.room_id AND r.closed_at IS NOT NULL))
                """).update();
    }

    record Relation(UUID id, UUID senderId, UUID recipientId, SocialApi.State state) {}
}
