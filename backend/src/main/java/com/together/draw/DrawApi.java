package com.together.draw;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

final class DrawApi {
    private DrawApi() {}

    enum Status { WAITING, PLAYING, SOLVED, OUT_OF_GUESSES, TIME_UP }
    enum Action { JOIN, GUESS, CLEAR, END }

    record Segment(
            @Min(0) @Max(1000) int x1,
            @Min(0) @Max(1000) int y1,
            @Min(0) @Max(1000) int x2,
            @Min(0) @Max(1000) int y2) {}

    record Strokes(@NotNull UUID roundId, @NotNull @Size(min = 1, max = 48)
                   List<@NotNull @Valid Segment> segments) {}

    record Command(@NotNull UUID roundId, @NotNull Action action, @Size(max = 80) String answer) {}

    record State(UUID roundId, UUID drawerId, UUID guesserId, Status status, String word,
                 int guessesLeft, int score, Instant deadline, List<Segment> drawing) {}

    record View(Instant serverTime, State round) {}
}
