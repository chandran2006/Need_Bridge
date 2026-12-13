package com.needbridge.backend.security;

import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Small in-memory sliding-window rate limiter for administrator endpoints.
 *
 * It keeps a short history of attempts per key (for example an IP address).
 * This is enough to slow down brute-force attempts on a single instance.
 * For a multi-instance deployment, move the counters to a shared store.
 */
@Component
public class AdminRateLimiter {

    private static final int MAX_TRACKED_KEYS = 10_000;

    private final Map<String, Deque<Long>> attempts = new ConcurrentHashMap<>();

    /**
     * Records one attempt for the key.
     *
     * @return true when the attempt is allowed, false when the limit is reached
     */
    public boolean tryAcquire(String key, int maxAttempts, long windowSeconds) {
        long now = System.currentTimeMillis();
        long windowMs = windowSeconds * 1000L;

        if (attempts.size() > MAX_TRACKED_KEYS) {
            attempts.clear();
        }

        Deque<Long> history = attempts.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (history) {
            while (!history.isEmpty() && now - history.peekFirst() > windowMs) {
                history.pollFirst();
            }
            if (history.size() >= maxAttempts) {
                return false;
            }
            history.addLast(now);
            return true;
        }
    }

    /** Clears the history for a key, for example after a successful sign-in. */
    public void reset(String key) {
        attempts.remove(key);
    }
}
