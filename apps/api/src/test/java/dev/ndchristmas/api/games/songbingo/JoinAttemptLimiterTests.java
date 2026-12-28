package dev.ndchristmas.api.games.songbingo;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

class JoinAttemptLimiterTests {

    private Instant now = Instant.parse("2026-12-24T20:00:00Z");

    private final Clock clock = new Clock() {
        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    };

    private final JoinAttemptLimiter limiter = new JoinAttemptLimiter(clock);

    @Test
    void blocksAnAddressAfterThirtyWrongCodesInAMinute() {
        for (int i = 0; i < 29; i++) {
            limiter.recordFailure("10.0.0.1");
        }
        assertThat(limiter.isBlocked("10.0.0.1")).isFalse();

        limiter.recordFailure("10.0.0.1");

        assertThat(limiter.isBlocked("10.0.0.1")).isTrue();
        assertThat(limiter.isBlocked("10.0.0.2")).isFalse();
    }

    @Test
    void forgetsFailuresOlderThanAMinute() {
        for (int i = 0; i < 30; i++) {
            limiter.recordFailure("10.0.0.1");
        }

        now = now.plus(Duration.ofSeconds(61));

        assertThat(limiter.isBlocked("10.0.0.1")).isFalse();
    }
}
