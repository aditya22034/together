package com.together.room;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class MessageRepository {
    private final JdbcClient jdbc;

    MessageRepository(JdbcClient jdbc) { this.jdbc = jdbc; }

    RoomApi.Message insert(UUID room, UUID author, String body) {
        return jdbc.sql("""
                WITH saved AS (INSERT INTO messages(room_id, author_id, body) VALUES (?, ?, ?) RETURNING *)
                SELECT saved.id::text, saved.author_id, a.display_name AS author_name, saved.body, saved.sent_at
                FROM saved JOIN accounts a ON a.id = saved.author_id
                """).params(room, author, body).query(RoomApi.Message.class).single();
    }

    List<RoomApi.Message> list(UUID room, UUID viewer, long before, int limit) {
        return jdbc.sql("""
                SELECT m.id::text, m.author_id, a.display_name AS author_name, m.body, m.sent_at
                FROM messages m JOIN accounts a ON a.id = m.author_id
                WHERE m.room_id = ? AND m.id < ? AND NOT EXISTS (SELECT 1 FROM user_blocks b
                    WHERE (b.blocker_id = ? AND b.blocked_id = m.author_id)
                    OR (b.blocker_id = m.author_id AND b.blocked_id = ?))
                ORDER BY m.id DESC LIMIT ?
                """).params(room, before, viewer, viewer, limit).query(RoomApi.Message.class).list();
    }
}
