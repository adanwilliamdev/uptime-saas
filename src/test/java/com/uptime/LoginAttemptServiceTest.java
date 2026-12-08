package com.uptime;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import com.uptime.service.LoginAttemptService;

class LoginAttemptServiceTest {

    static class MutableClock extends Clock {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
        void advance(Duration d) { now = now.plus(d); }
    }

    private final MutableClock clock = new MutableClock();
    private final LoginAttemptService service = new LoginAttemptService(3, Duration.ofMinutes(15), clock);

    @Test
    void bloqueiaAposLimiteDeFalhas() {
        service.recordFailure("a@x.com");
        service.recordFailure("a@x.com");
        assertThat(service.isBlocked("a@x.com")).isFalse();
        service.recordFailure("a@x.com");
        assertThat(service.isBlocked("a@x.com")).isTrue();
        assertThat(service.isBlocked("outro@x.com")).isFalse();
    }

    @Test
    void desbloqueiaDepoisDoPeriodoEReiniciaContagem() {
        for (int i = 0; i < 3; i++) service.recordFailure("a@x.com");
        clock.advance(Duration.ofMinutes(16));
        assertThat(service.isBlocked("a@x.com")).isFalse();
        service.recordFailure("a@x.com");
        assertThat(service.isBlocked("a@x.com")).isFalse();
    }

    @Test
    void sucessoZeraContador() {
        service.recordFailure("a@x.com");
        service.recordFailure("a@x.com");
        service.recordSuccess("a@x.com");
        service.recordFailure("a@x.com");
        assertThat(service.isBlocked("a@x.com")).isFalse();
    }

    @Test
    void falhasDuranteOBloqueioNaoEstendemOPeriodo() {
        LoginAttemptService s = new LoginAttemptService(1, Duration.ofMinutes(10), clock);
        s.recordFailure("z");
        clock.advance(Duration.ofMinutes(9));
        s.recordFailure("z");
        clock.advance(Duration.ofMinutes(2));
        assertThat(s.isBlocked("z")).isFalse();
    }
}
