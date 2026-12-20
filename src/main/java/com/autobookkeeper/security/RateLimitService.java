package com.autobookkeeper.security;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory fixed-window rate limiter. Good enough for a single instance
 * deployment; swap for Redis if the service is ever scaled horizontally.
 */
@Service
public class RateLimitService {

    private static final int CLEANUP_THRESHOLD = 10_000;

    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    private static final class Window {
        private final long start;
        private int count;

        private Window(long start, int initialCount) {
            this.start = start;
            this.count = initialCount;
        }
    }

    /**
     * Counts one attempt for {@code key} and reports whether it is within {@code limit}.
     */
    public boolean tryAcquire(String key, int limit, long windowSeconds) {
        long now = Instant.now().getEpochSecond();
        long windowStart = now - (now % windowSeconds);
        Window window = windows.compute(key, (k, current) -> {
            if (current == null || current.start != windowStart) {
                return new Window(windowStart, 1);
            }
            current.count++;
            return current;
        });
        if (windows.size() > CLEANUP_THRESHOLD) {
            windows.entrySet().removeIf(entry -> entry.getValue().start != windowStart);
        }
        return window.count <= limit;
    }

    public long retryAfterSeconds(long windowSeconds) {
        long now = Instant.now().getEpochSecond();
        long remaining = windowSeconds - (now % windowSeconds);
        return remaining <= 0 ? windowSeconds : remaining;
    }

    public void reset() {
        windows.clear();
    }
}
