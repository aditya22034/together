package com.together.game;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class GameRepository {
    private final JdbcClient jdbc;
    GameRepository(JdbcClient jdbc) { this.jdbc = jdbc; }

    Optional<Round> find(UUID room) {
        return jdbc.sql("SELECT * FROM room_games WHERE room_id = ?").param(room).query(Round.class).optional();
    }

    void insert(UUID room, UUID game, UUID user, GameApi.Kind kind) {
        jdbc.sql("""
                INSERT INTO room_games (room_id, game_id, first_player, kind, board)
                VALUES (?, ?, ?, ?, ?)
                """).params(room, game, user, kind.name(), BoardRules.empty(kind)).update();
    }

    void join(UUID room, UUID second) {
        jdbc.sql("UPDATE room_games SET second_player = ?, revision = revision + 1 WHERE room_id = ?")
                .params(second, room).update();
    }

    void move(UUID room, BoardRules.Move move, int next) {
        jdbc.sql("UPDATE room_games SET board = ?, winner = ?, turn = ?, revision = revision + 1 WHERE room_id = ?")
                .param(move.board()).param(move.winner()).param(next).param(room).update();
    }

    void vote(UUID room, int seat, int choice) {
        String sql = seat == 1
                ? "UPDATE room_games SET first_vote = ?, revision = revision + 1 WHERE room_id = ?"
                : "UPDATE room_games SET second_vote = ?, revision = revision + 1 WHERE room_id = ?";
        jdbc.sql(sql).params(choice, room).update();
    }

    void next(UUID room) {
        jdbc.sql("""
                UPDATE room_games SET card_number = (card_number + 1) % 14000,
                  first_vote = NULL, second_vote = NULL, revision = revision + 1 WHERE room_id = ?
                """).param(room).update();
    }

    void delete(UUID room) {
        jdbc.sql("DELETE FROM room_games WHERE room_id = ?").param(room).update();
    }

    record Round(UUID gameId, GameApi.Kind kind, UUID firstPlayer, UUID secondPlayer,
                 String board, int turn, Integer winner, int cardNumber, Integer firstVote,
                 Integer secondVote, int revision) {
        int seat(UUID user) {
            if (user.equals(firstPlayer)) return 1;
            return user.equals(secondPlayer) ? 2 : 0;
        }

        boolean revealed() { return firstVote != null && secondVote != null; }

        GameApi.State view(UUID user) {
            int seat = seat(user);
            Integer mine = seat == 1 ? firstVote : seat == 2 ? secondVote : null;
            Integer theirs = seat == 1 ? secondVote : seat == 2 ? firstVote : null;
            return new GameApi.State(gameId, kind, firstPlayer, secondPlayer, board, turn, winner,
                    kind == GameApi.Kind.ICEBREAKER ? IcebreakerDeck.card(cardNumber) : null,
                    mine, revealed() ? theirs : null, theirs != null, revision);
        }
    }
}
