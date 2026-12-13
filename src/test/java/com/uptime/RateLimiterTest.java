package com.uptime;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import com.uptime.service.RateLimiter;

class RateLimiterTest {

    /** Relógio controlável. */
    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-01-01T00:00:00Z");

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @Test
    void permiteAteOMaximoEBloqueiaDepois() {
        RateLimiter limiter = new RateLimiter(3, Duration.ofMinutes(10), new MutableClock());
        assertThat(limiter.tryAcquire("ip")).isTrue();
        assertThat(limiter.tryAcquire("ip")).isTrue();
        assertThat(limiter.tryAcquire("ip")).isTrue();
        assertThat(limiter.tryAcquire("ip")).isFalse();
    }

    @Test
    void chavesSaoIndependentes() {
        RateLimiter limiter = new RateLimiter(1, Duration.ofMinutes(10), new MutableClock());
        assertThat(limiter.tryAcquire("a")).isTrue();
        assertThat(limiter.tryAcquire("a")).isFalse();
        assertThat(limiter.tryAcquire("b")).isTrue();
    }

    @Test
    void cotaVoltaAposAJanela() {
        MutableClock clock = new MutableClock();
        RateLimiter limiter = new RateLimiter(1, Duration.ofMinutes(10), clock);
        assertThat(limiter.tryAcquire("ip")).isTrue();
        assertThat(limiter.tryAcquire("ip")).isFalse();
        clock.advance(Duration.ofMinutes(10));
        assertThat(limiter.tryAcquire("ip")).isTrue();
    }

    @Test
    void hitEIsLimitedContamFalhas() {
        MutableClock clock = new MutableClock();
        RateLimiter limiter = new RateLimiter(2, Duration.ofMinutes(15), clock);
        assertThat(limiter.isLimited("ip")).isFalse();
        limiter.hit("ip");
        assertThat(limiter.isLimited("ip")).isFalse();
        limiter.hit("ip");
        assertThat(limiter.isLimited("ip")).isTrue();
        clock.advance(Duration.ofMinutes(15));
        assertThat(limiter.isLimited("ip")).isFalse();
    }

    @Test
    void maximoZeroDesativaOLimite() {
        RateLimiter limiter = new RateLimiter(0, Duration.ofMinutes(1), new MutableClock());
        for (int i = 0; i < 100; i++) {
            assertThat(limiter.tryAcquire("ip")).isTrue();
            limiter.hit("ip");
        }
        assertThat(limiter.isLimited("ip")).isFalse();
    }
}
