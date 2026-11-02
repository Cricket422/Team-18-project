package com.groupproject.hardwareapi.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * Allows at most {@code max} actions per key (a user or an IP address) in any rolling {@code window}, e.g. 10
 * feedback reports an hour. Kept in memory, so it resets when the app restarts and isn't shared between servers;
 * enough to stop one person flooding a form, not a defence against a determined attacker.
 */
public class RateLimiter {

    private final int max;
    private final Duration window;
    private final Clock clock;
    private final Map<String, Deque<Instant>> recent = new HashMap<>();

    public RateLimiter(int max, Duration window, Clock clock) {
        this.max = max;
        this.window = window;
        this.clock = clock;
    }

    /** Records an attempt and says whether it's allowed. Refused attempts aren't counted. */
    public synchronized boolean tryAcquire(String key) {
        Instant now = clock.instant();
        Deque<Instant> times = recent.computeIfAbsent(key, k -> new ArrayDeque<>());
        while (!times.isEmpty() && !times.peekFirst().isAfter(now.minus(window))) {
            times.removeFirst();
        }
        if (times.size() >= max) {
            return false;
        }
        times.addLast(now);
        if (recent.size() > 10_000) {                       // forget keys with nothing recent, so memory stays bounded
            recent.values().removeIf(t -> t.isEmpty() || !t.peekLast().isAfter(now.minus(window)));
        }
        return true;
    }
}
