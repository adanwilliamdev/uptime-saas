package com.uptime;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.uptime.config.UptimeProperties;
import com.uptime.service.LoginAttemptLimiter;

class LoginAttemptLimiterTest {

    private static LoginAttemptLimiter limiter(int max) {
        return new LoginAttemptLimiter(new UptimeProperties(
                new UptimeProperties.Security("x".repeat(32), 60, "uptime-saas"), null, null,
                new UptimeProperties.Limits(50, 20), new UptimeProperties.Retention(90),
                new UptimeProperties.Checks(false), new UptimeProperties.Login(max, 15)));
    }

    @Test
    void bloqueiaAposMaximoDeFalhasEResetaNoSucesso() {
        LoginAttemptLimiter l = limiter(3);
        assertThat(l.isBlocked("a@x.com")).isFalse();
        l.recordFailure("a@x.com");
        l.recordFailure("a@x.com");
        assertThat(l.isBlocked("a@x.com")).isFalse();
        l.recordFailure("a@x.com");
        assertThat(l.isBlocked("a@x.com")).isTrue();
        assertThat(l.isBlocked("b@x.com")).isFalse();
        l.reset("a@x.com");
        assertThat(l.isBlocked("a@x.com")).isFalse();
    }
}
