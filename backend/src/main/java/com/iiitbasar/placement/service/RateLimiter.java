package com.iiitbasar.placement.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * Counts requests per key in fixed time windows. The counts are kept in memory, so they are
 * lost on a restart and are not shared if several copies of the backend run.
 */
@Component
public class RateLimiter {

    private record Window(Instant endsAt, int count) {
    }

    private final Map<String, Window> windows = new HashMap<>();
    private final Clock clock;
    private final Duration length;
    private Instant nextCleanup = Instant.MIN;

    public RateLimiter(
            Clock clock,
            @Value("${app.password-reset.rate-limit-window-minutes}") long windowMinutes) {

        this.clock = clock;
        this.length = Duration.ofMinutes(windowMinutes);
    }

    /** Counts one request. Returns false if the key has already used its limit in this window. */
    public synchronized boolean allow(String key, int limit) {
        Instant now = clock.instant();

        // Drops finished windows now and then, so the map cannot grow for ever.
        if (!now.isBefore(nextCleanup)) {
            windows.values().removeIf(window -> !now.isBefore(window.endsAt()));
            nextCleanup = now.plus(length);
        }

        Window window = windows.get(key);
        if (window == null || !now.isBefore(window.endsAt())) {
            window = new Window(now.plus(length), 0);
        }
        if (window.count() >= limit) {
            return false;
        }
        windows.put(key, new Window(window.endsAt(), window.count() + 1));
        return true;
    }
}
