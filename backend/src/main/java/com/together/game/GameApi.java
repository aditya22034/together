package com.together.game;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public final class GameApi {
    private GameApi() {}
    public enum Kind { TIC_TAC_TOE, FOUR_IN_A_ROW, ICEBREAKER }
    public enum Action { JOIN, MOVE, VOTE, NEXT, END }
    public record Start(@NotNull Kind kind) {}
    public record Command(@NotNull UUID gameId, @NotNull Integer revision, @NotNull Action action, Integer value) {}
    public record Card(String question, String first, String second) {}
    public record State(UUID gameId, Kind kind, UUID firstPlayer, UUID secondPlayer,
                        String board, int turn, Integer winner, Card card,
                        Integer yourVote, Integer otherVote, boolean otherVoted, int revision) {}
}
