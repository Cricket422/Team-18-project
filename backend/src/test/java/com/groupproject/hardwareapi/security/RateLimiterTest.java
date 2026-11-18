package com.groupproject.hardwareapi.security;

import com.groupproject.hardwareapi.testing.UnitTest;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

@UnitTest
class RateLimiterTest {

    /** A clock the test moves by hand. */
    private static final class TestClock extends Clock {
        Instant now = Instant.parse("2026-11-02T12:00:00Z");

        @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    @Test
    void allowsMaxPerWindow_perKey_thenFreesUpAsTimePasses() {
        TestClock clock = new TestClock();
        RateLimiter limiter = new RateLimiter(2, Duration.ofHours(1), clock);

        assertThat(limiter.tryAcquire("ip:1")).isTrue();
        clock.now = clock.now.plusSeconds(600);
        assertThat(limiter.tryAcquire("ip:1")).isTrue();
        assertThat(limiter.tryAcquire("ip:1")).isFalse();        // third within the hour
        assertThat(limiter.tryAcquire("ip:2")).isTrue();         // other keys are separate

        clock.now = clock.now.plusSeconds(3000);                 // the first attempt is now an hour old
        assertThat(limiter.tryAcquire("ip:1")).isTrue();
        assertThat(limiter.tryAcquire("ip:1")).isFalse();
    }

    @Test
    void refusedAttempts_dontCount() {
        TestClock clock = new TestClock();
        RateLimiter limiter = new RateLimiter(1, Duration.ofMinutes(10), clock);
        assertThat(limiter.tryAcquire("u")).isTrue();
        for (int i = 0; i < 5; i++) {
            clock.now = clock.now.plusSeconds(60);
            assertThat(limiter.tryAcquire("u")).isFalse();
        }
        clock.now = clock.now.plusSeconds(301);                  // 10 minutes after the only allowed one
        assertThat(limiter.tryAcquire("u")).isTrue();
    }

    @Test
    void forgettingOldKeys_toSaveMemory_keepsLimitsThatStillApply() {
        TestClock clock = new TestClock();
        RateLimiter limiter = new RateLimiter(1, Duration.ofHours(1), clock);
        assertThat(limiter.tryAcquire("old")).isTrue();
        clock.now = clock.now.plusSeconds(1800);
        assertThat(limiter.tryAcquire("busy")).isTrue();
        clock.now = clock.now.plusSeconds(1801);                  // "old" is now over an hour ago, "busy" isn't
        for (int i = 0; i < 10_001; i++) {                       // enough keys to trigger the clean-up
            limiter.tryAcquire("visitor-" + i);
        }
        assertThat(limiter.tryAcquire("busy")).isFalse();        // still limited: its attempt is recent
        assertThat(limiter.tryAcquire("old")).isTrue();          // forgotten, and allowed again anyway
    }
}
