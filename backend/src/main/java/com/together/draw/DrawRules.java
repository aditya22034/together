package com.together.draw;

import java.text.Normalizer;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

final class DrawRules {
    static final Duration ROUND_LENGTH = Duration.ofSeconds(90);
    static final int MAX_GUESSES = 5;
    static final int MAX_SEGMENTS = 3600;
    private static final int MAX_SCORE = 1000;

    private DrawRules() {}

    static int score(Instant guessTime, Instant deadline) {
        if (!guessTime.isBefore(deadline)) return 0;
        long remaining = Duration.between(guessTime, deadline).toMillis();
        long total = ROUND_LENGTH.toMillis();
        return (int) Math.clamp(Math.ceilDiv(remaining * MAX_SCORE, total), 1, MAX_SCORE);
    }

    static boolean correct(String answer, String word) {
        return normalized(answer).equals(normalized(word));
    }

    private static String normalized(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFKC).strip()
                .toLowerCase(Locale.ROOT).replaceAll("[\\s-]+", " ");
    }
}
