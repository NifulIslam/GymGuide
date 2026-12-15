package com.gymguide.security;

import com.gymguide.common.TooManyRequestsException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RateLimiterTest {

    static final class MutableClock extends Clock {
        Instant now = Instant.parse("2026-12-16T12:00:00Z");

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
    }

    @Test
    void blocksAfterLimitAndRecoversAfterWindow() {
        MutableClock clock = new MutableClock();
        RateLimiter limiter = new RateLimiter(clock);
        for (int i = 0; i < 3; i++) limiter.hit("k", 3, Duration.ofMinutes(1));
        assertThatThrownBy(() -> limiter.hit("k", 3, Duration.ofMinutes(1)))
                .isInstanceOfSatisfying(TooManyRequestsException.class, e -> assertThat(e.retryAfterSeconds()).isEqualTo(60));

        clock.now = clock.now.plusSeconds(45);
        assertThatThrownBy(() -> limiter.hit("k", 3, Duration.ofMinutes(1)))
                .isInstanceOfSatisfying(TooManyRequestsException.class, e -> assertThat(e.retryAfterSeconds()).isEqualTo(15));

        clock.now = clock.now.plusSeconds(15);
        assertThatCode(() -> limiter.hit("k", 3, Duration.ofMinutes(1))).doesNotThrowAnyException();
    }

    @Test
    void keysAreIndependentAndResettable() {
        RateLimiter limiter = new RateLimiter(new MutableClock());
        limiter.hit("a", 1, Duration.ofMinutes(1));
        assertThatCode(() -> limiter.hit("b", 1, Duration.ofMinutes(1))).doesNotThrowAnyException();
        limiter.reset("a");
        assertThatCode(() -> limiter.hit("a", 1, Duration.ofMinutes(1))).doesNotThrowAnyException();
    }
}
