package com.together.shared;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class RequestLimits {
    private static final int MAX_KEYS = 25_000;
    private final Map<String, Window> windows = new HashMap<>();

    public synchronized void check(String key, int max, Duration duration) {
        long now = System.currentTimeMillis();
        Window window = windows.get(key);
        if (window == null || window.endsAt <= now) {
            if (window == null && windows.size() >= MAX_KEYS) {
                throw limited();
            }
            window = new Window(now + duration.toMillis());
            windows.put(key, window);
        }
        if (window.count >= max) {
            throw limited();
        }
        window.count++;
    }

    @Scheduled(fixedDelay = 60_000)
    synchronized void prune() {
        long now = System.currentTimeMillis();
        windows.values().removeIf(window -> window.endsAt <= now);
    }

    private ResponseStatusException limited() {
        return new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many requests. Try again shortly.");
    }

    private static class Window {
        final long endsAt;
        int count;
        Window(long endsAt) { this.endsAt = endsAt; }
    }
}
