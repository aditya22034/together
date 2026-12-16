package com.together.game;

import static com.together.game.GameApi.Kind.*;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

final class BoardRules {
    private static final int[][] DIRECTIONS = {{0, 1}, {1, 0}, {1, 1}, {1, -1}};

    private BoardRules() {}

    static String empty(GameApi.Kind kind) {
        return switch (kind) {
            case TIC_TAC_TOE -> ".".repeat(9);
            case FOUR_IN_A_ROW -> ".".repeat(42);
            case ICEBREAKER -> "";
        };
    }

    static Move play(GameApi.Kind kind, String board, int player, int choice) {
        if (kind == ICEBREAKER) throw invalid();
        int columns = kind == TIC_TAC_TOE ? 3 : 7;
        int rows = board.length() / columns;
        int target = kind == TIC_TAC_TOE ? 3 : 4;
        int index = kind == TIC_TAC_TOE ? choice : lowestFree(board, rows, columns, choice);
        if (index < 0 || index >= board.length() || board.charAt(index) != '.') throw invalid();
        char[] updated = board.toCharArray();
        updated[index] = (char) ('0' + player);
        Integer winner = null;
        for (int[] direction : DIRECTIONS) {
            int length = 1 + count(updated, columns, index, direction[0], direction[1])
                    + count(updated, columns, index, -direction[0], -direction[1]);
            if (length >= target) { winner = player; break; }
        }
        String result = new String(updated);
        if (winner == null && result.indexOf('.') < 0) winner = 0;
        return new Move(result, winner);
    }

    private static int lowestFree(String board, int rows, int columns, int column) {
        if (column < 0 || column >= columns) return -1;
        for (int row = rows - 1; row >= 0; row--) {
            int index = row * columns + column;
            if (board.charAt(index) == '.') return index;
        }
        return -1;
    }

    private static int count(char[] board, int columns, int index, int dy, int dx) {
        char mark = board[index];
        int row = index / columns + dy;
        int column = index % columns + dx;
        int matches = 0;
        while (row >= 0 && row < board.length / columns && column >= 0 && column < columns
                && board[row * columns + column] == mark) {
            matches++;
            row += dy;
            column += dx;
        }
        return matches;
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose an available square or column.");
    }

    record Move(String board, Integer winner) {}
}
