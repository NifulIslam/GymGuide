package com.gymguide.security;

import com.gymguide.common.TooManyRequestsException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Fixed-window, in-memory rate limiter. Good enough for a single instance;
 * swap for Redis/Bucket4j when running several replicas.
 */
@Component
public class RateLimiter {

    private record Window(long startMillis, long windowMillis, int count) {
    }

    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private final Clock clock;

    public RateLimiter() {
        this(Clock.systemUTC());
    }

    RateLimiter(Clock clock) {
        this.clock = clock;
    }

    /** Counts one hit for key; throws when the limit for the current window is exceeded. */
    public void hit(String key, int limit, Duration window) {
        long now = clock.millis();
        long size = window.toMillis();
        Window w = windows.compute(key, (k, old) ->
                old == null || now - old.startMillis() >= old.windowMillis()
                        ? new Window(now, size, 1)
                        : new Window(old.startMillis(), old.windowMillis(), old.count() + 1));
        if (w.count() > limit) {
            long retry = Math.max(1, (w.startMillis() + w.windowMillis() - now + 999) / 1000);
            throw new TooManyRequestsException(retry);
        }
    }

    public void reset(String key) {
        windows.remove(key);
    }

    public void clear() {
        windows.clear();
    }

    @Scheduled(fixedDelay = 600_000)
    void evictExpired() {
        long now = clock.millis();
        windows.entrySet().removeIf(e -> now - e.getValue().startMillis() >= e.getValue().windowMillis());
    }
}
