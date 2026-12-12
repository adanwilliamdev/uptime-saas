package com.uptime;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import com.uptime.config.IpRateLimitFilter;

class IpRateLimitFilterTest {

    /** Relógio mutável para testar a janela sem dormir. */
    private static final class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-01-01T00:00:00Z");

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    @Test
    void bloqueiaAposOLimiteEReabreNaProximaJanela() {
        MutableClock clock = new MutableClock();
        IpRateLimitFilter filter = IpRateLimitFilter.forTest(3, clock);

        assertThat(filter.tryAcquire("1.1.1.1")).isTrue();
        assertThat(filter.tryAcquire("1.1.1.1")).isTrue();
        assertThat(filter.tryAcquire("1.1.1.1")).isTrue();
        assertThat(filter.tryAcquire("1.1.1.1")).isFalse();
        assertThat(filter.tryAcquire("2.2.2.2")).isTrue(); // outro IP não é afetado

        clock.advance(Duration.ofSeconds(61));
        assertThat(filter.tryAcquire("1.1.1.1")).isTrue();
    }
}
