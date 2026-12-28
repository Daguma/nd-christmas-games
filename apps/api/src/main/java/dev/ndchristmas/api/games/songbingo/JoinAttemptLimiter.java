package dev.ndchristmas.api.games.songbingo;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

import org.springframework.stereotype.Component;

/**
 * Slows down code guessing. Only wrong codes count: behind the dev proxy every phone shares one
 * address, and joining correctly must never be throttled by the family's own traffic.
 */
@Component
class JoinAttemptLimiter {

    private static final int MAX_FAILURES = 30;
    private static final Duration WINDOW = Duration.ofMinutes(1);

    private final Map<String, Deque<Instant>> failures = new HashMap<>();
    private final Clock clock;

    JoinAttemptLimiter(Clock clock) {
        this.clock = clock;
    }

    synchronized boolean isBlocked(String address) {
        return recent(address).size() >= MAX_FAILURES;
    }

    synchronized void recordFailure(String address) {
        Deque<Instant> recent = recent(address);
        recent.addLast(clock.instant());
        failures.put(address, recent);
    }

    private Deque<Instant> recent(String address) {
        Deque<Instant> attempts = failures.getOrDefault(address, new ArrayDeque<>());
        Instant limit = clock.instant().minus(WINDOW);
        while (!attempts.isEmpty() && attempts.peekFirst().isBefore(limit)) {
            attempts.removeFirst();
        }
        if (attempts.isEmpty()) {
            failures.remove(address);
        }
        return attempts;
    }
}
