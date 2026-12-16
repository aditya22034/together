package com.together.moderation;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class ModerationRepository {
    private final JdbcClient jdbc;
    ModerationRepository(JdbcClient jdbc) { this.jdbc = jdbc; }

    boolean moderator(UUID user) {
        return jdbc.sql("""
                SELECT EXISTS(SELECT 1 FROM accounts WHERE id = ? AND is_moderator AND suspended_at IS NULL AND deleted_at IS NULL)
                """).param(user).query(Boolean.class).single();
    }

    boolean reportable(UUID reporter, UUID subject, UUID room) {
        if (room == null) {
            return jdbc.sql("""
                    SELECT EXISTS(SELECT 1 FROM accounts a WHERE a.id = :subject AND a.deleted_at IS NULL
                      AND (a.discoverable OR EXISTS (SELECT 1 FROM connections c WHERE
                        (c.sender_id = :reporter AND c.recipient_id = a.id) OR
                        (c.recipient_id = :reporter AND c.sender_id = a.id))))
                    """).param("reporter", reporter).param("subject", subject).query(Boolean.class).single();
        }
        return jdbc.sql("""
                SELECT EXISTS(SELECT 1 FROM room_members m JOIN room_members n ON n.room_id = m.room_id
                    WHERE m.room_id = ? AND m.account_id = ? AND n.account_id = ?)
                """).params(room, reporter, subject).query(Boolean.class).single();
    }

    void report(UUID reporter, ModerationApi.Create input) {
        jdbc.sql("""
                INSERT INTO user_reports (id, reporter_id, subject_id, room_id, reason, detail)
                VALUES (?, ?, ?, ?, ?, ?)
                """).param(UUID.randomUUID()).param(reporter).param(input.subjectId()).param(input.roomId())
                .param(input.reason().name()).param(input.detail().strip()).update();
    }

    List<ModerationApi.Entry> queue() {
        return jdbc.sql("""
                SELECT r.id, r.subject_id, a.display_name AS subject_name, r.reason, r.detail, r.state, r.created_at,
                       a.suspended_at IS NOT NULL AS suspended
                FROM user_reports r JOIN accounts a ON a.id = r.subject_id
                WHERE r.state = 'OPEN' OR (a.suspended_at IS NOT NULL AND a.deleted_at IS NULL)
                ORDER BY (r.state = 'OPEN') DESC, r.created_at DESC LIMIT 100
                """).query(ModerationApi.Entry.class).list();
    }

    Optional<Target> lockReport(UUID id) {
        return jdbc.sql("SELECT subject_id, state FROM user_reports WHERE id = ? FOR UPDATE")
                .param(id).query(Target.class).optional();
    }

    void resolve(UUID report, UUID moderator, String state) {
        jdbc.sql("UPDATE user_reports SET state = ?, resolved_by = ?, resolved_at = now() WHERE id = ?")
                .params(state, moderator, report).update();
    }

    int suspend(UUID subject) {
        int changed = jdbc.sql("""
                UPDATE accounts SET suspended_at = now() WHERE id = ? AND suspended_at IS NULL
                    AND deleted_at IS NULL AND NOT is_moderator
                """).param(subject).update();
        if (changed == 1) {
            jdbc.sql("DELETE FROM account_sessions WHERE account_id = ?").param(subject).update();
            jdbc.sql("DELETE FROM quick_play WHERE account_id = ?").param(subject).update();
        }
        return changed;
    }

    int restore(UUID subject) {
        return jdbc.sql("UPDATE accounts SET suspended_at = NULL WHERE id = ? AND suspended_at IS NOT NULL AND deleted_at IS NULL")
                .param(subject).update();
    }

    void audit(UUID report, UUID moderator, UUID subject, ModerationApi.Action action) {
        jdbc.sql("""
                INSERT INTO moderator_actions (moderator_id, subject_id, action, report_id) VALUES (?, ?, ?, ?)
                """).params(moderator, subject, action.name(), report).update();
    }

    record Target(UUID subjectId, String state) {}
}
