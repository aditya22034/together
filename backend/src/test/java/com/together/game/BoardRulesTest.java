package com.together.game;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import static com.together.game.GameApi.Kind.*;
import static org.assertj.core.api.Assertions.*;

class BoardRulesTest {
    @Test
    void fourInARowDropsAndRecognizesDiagonalAcrossRows() {
        String board = BoardRules.empty(FOUR_IN_A_ROW);
        int[][] moves = {{1, 0}, {2, 1}, {1, 1}, {2, 2}, {2, 2}, {1, 2}, {2, 3}, {2, 3}, {2, 3}};
        for (int[] move : moves) board = BoardRules.play(FOUR_IN_A_ROW, board, move[0], move[1]).board();
        var finalMove = BoardRules.play(FOUR_IN_A_ROW, board, 1, 3);
        assertThat(finalMove.winner()).isEqualTo(1);
        assertThat(finalMove.board().charAt(17)).isEqualTo('1');
    }

    @Test
    void invalidMovesAndDrawsAreResolvedByTheServer() {
        assertThatThrownBy(() -> BoardRules.play(TIC_TAC_TOE, "1........", 2, 0)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> BoardRules.play(FOUR_IN_A_ROW, BoardRules.empty(FOUR_IN_A_ROW), 1, 7))
                .isInstanceOf(ResponseStatusException.class);
        assertThat(BoardRules.play(TIC_TAC_TOE, "12112221.", 1, 8).winner()).isEqualTo(0);
    }
}
