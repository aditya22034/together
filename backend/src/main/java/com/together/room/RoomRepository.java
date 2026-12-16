package com.together.room;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class RoomRepository {
    private final JdbcClient jdbc;

    RoomRepository(JdbcClient jdbc) { this.jdbc = jdbc; }

    void insert(UUID id, UUID owner, String title, String code, RoomApi.Kind kind) {
        jdbc.sql("INSERT INTO rooms(id, owner_id, title, invite_code, kind) VALUES (?, ?, ?, ?, ?)")
                .params(id, owner, title, code, kind.name()).update();
    }

    Optional<Room> find(UUID id) {
        return jdbc.sql("SELECT * FROM rooms WHERE id = ? AND closed_at IS NULL")
                .param(id).query(Room.class).optional();
    }

    Optional<Room> lock(UUID id) {
        return jdbc.sql("SELECT * FROM rooms WHERE id = ? AND closed_at IS NULL FOR UPDATE")
                .param(id).query(Room.class).optional();
    }

    Optional<Room> lockByInvite(String code) {
        return jdbc.sql("SELECT * FROM rooms WHERE invite_code = ? AND kind = 'PRIVATE' AND closed_at IS NULL FOR UPDATE")
                .param(code).query(Room.class).optional();
    }

    int addMember(UUID room, UUID account) {
        return jdbc.sql("""
                INSERT INTO room_members(room_id, account_id) VALUES (?, ?) ON CONFLICT DO NOTHING
                """).params(room, account).update();
    }

    int removeMember(UUID room, UUID account) {
        return jdbc.sql("DELETE FROM room_members WHERE room_id = ? AND account_id = ?")
                .params(room, account).update();
    }

    void close(UUID id) {
        jdbc.sql("UPDATE rooms SET closed_at = clock_timestamp() WHERE id = ?").param(id).update();
    }

    boolean canAccess(UUID room, UUID account) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM room_members m JOIN rooms r ON r.id = m.room_id
                    JOIN accounts a ON a.id = m.account_id
                    WHERE m.room_id = ? AND m.account_id = ? AND r.closed_at IS NULL AND a.suspended_at IS NULL
                    AND NOT EXISTS (
                        SELECT 1 FROM user_blocks b WHERE
                        (b.blocker_id = m.account_id AND b.blocked_id = r.owner_id)
                        OR (b.blocked_id = m.account_id AND b.blocker_id = r.owner_id)
                    ))
                """).params(room, account).query(Boolean.class).single();
    }

    boolean blockedPair(UUID first, UUID second) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM user_blocks WHERE
                    (blocker_id = ? AND blocked_id = ?) OR (blocked_id = ? AND blocker_id = ?))
                """).params(first, second, first, second).query(Boolean.class).single();
    }

    List<RoomApi.Summary> list(UUID account) {
        return jdbc.sql("""
                SELECT r.id, r.title, r.owner_id, r.created_at, r.kind FROM rooms r JOIN room_members m ON m.room_id = r.id
                WHERE m.account_id = ? AND r.closed_at IS NULL
                AND NOT EXISTS (SELECT 1 FROM user_blocks b WHERE
                    (b.blocker_id = m.account_id AND b.blocked_id = r.owner_id)
                    OR (b.blocked_id = m.account_id AND b.blocker_id = r.owner_id))
                ORDER BY r.created_at DESC LIMIT 200
                """).param(account).query(RoomApi.Summary.class).list();
    }

    List<RoomApi.Member> members(UUID room) {
        return jdbc.sql("""
                SELECT a.id, a.display_name AS name, a.avatar_url
                FROM room_members m JOIN accounts a ON a.id = m.account_id
                WHERE m.room_id = ? AND a.suspended_at IS NULL ORDER BY m.joined_at
                """).param(room).query(RoomApi.Member.class).list();
    }

    RoomApi.Watch updateWatch(UUID room, RoomApi.UpdateWatch input) {
        return jdbc.sql("""
                UPDATE rooms SET video_id = ?, video_position = ?, video_playing = ?, video_updated_at = clock_timestamp()
                WHERE id = ? RETURNING video_id, video_position AS position, video_playing AS playing, video_updated_at AS updated_at
                """).params(input.videoId(), input.position(), input.playing(), room).query(RoomApi.Watch.class).single();
    }

    record Room(UUID id, UUID ownerId, String title, String inviteCode, OffsetDateTime createdAt,
                String videoId, double videoPosition, boolean videoPlaying, OffsetDateTime videoUpdatedAt, RoomApi.Kind kind) {
        RoomApi.Summary summary() { return new RoomApi.Summary(id, title, ownerId, createdAt, kind); }
        RoomApi.Watch watch() {
            return videoId == null ? null : new RoomApi.Watch(videoId, videoPosition, videoPlaying, videoUpdatedAt);
        }
    }
}
