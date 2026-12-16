package com.together.draw;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import static com.together.draw.DrawApi.Status;

@Repository
class DrawRepository {
    private final JdbcClient jdbc;

    DrawRepository(JdbcClient jdbc) { this.jdbc = jdbc; }

    Optional<Round> find(UUID room) {
        return jdbc.sql("""
                SELECT round_id, drawer_id, guesser_id, word, deadline, attempts, score,
                       drawing::text AS drawing_json, jsonb_array_length(drawing) AS segment_count
                FROM draw_rounds WHERE room_id = ?
                """).param(room).query(Round.class).optional();
    }

    void create(UUID room, UUID round, UUID drawer, String word) {
        jdbc.sql("INSERT INTO draw_rounds(room_id, round_id, drawer_id, word) VALUES (?, ?, ?, ?)")
                .params(room, round, drawer, word).update();
    }

    void join(UUID room, UUID guesser, OffsetDateTime deadline) {
        jdbc.sql("UPDATE draw_rounds SET guesser_id = ?, deadline = ? WHERE room_id = ?")
                .params(guesser, deadline, room).update();
    }

    void guess(UUID room, int score) {
        jdbc.sql("UPDATE draw_rounds SET attempts = attempts + 1, score = ? WHERE room_id = ?")
                .params(score, room).update();
    }

    void append(UUID room, String segments) {
        jdbc.sql("UPDATE draw_rounds SET drawing = drawing || CAST(? AS jsonb) WHERE room_id = ?")
                .params(segments, room).update();
    }

    void clear(UUID room) {
        jdbc.sql("UPDATE draw_rounds SET drawing = '[]'::jsonb WHERE room_id = ?").param(room).update();
    }

    void end(UUID room) {
        jdbc.sql("DELETE FROM draw_rounds WHERE room_id = ?").param(room).update();
    }

    record Round(UUID roundId, UUID drawerId, UUID guesserId, String word, OffsetDateTime deadline,
                 int attempts, int score, String drawingJson, int segmentCount) {
        Status status(Instant now) {
            if (score > 0) return Status.SOLVED;
            if (attempts == DrawRules.MAX_GUESSES) return Status.OUT_OF_GUESSES;
            if (deadline == null) return Status.WAITING;
            return deadline.toInstant().isAfter(now) ? Status.PLAYING : Status.TIME_UP;
        }
    }
}
