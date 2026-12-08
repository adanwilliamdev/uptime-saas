package com.uptime.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "uptime")
public record UptimeProperties(Security security, Scheduler scheduler, Notifications notifications,
                               @DefaultValue Retention retention, @DefaultValue Limits limits) {

    public record Security(String secretKey,
                           int accessTokenExpireMinutes,
                           @DefaultValue("false") boolean allowPrivateTargets,
                           @DefaultValue("5") int maxLoginFailures,
                           @DefaultValue("15") int loginFailureWindowMinutes) {
    }

    public record Scheduler(boolean enabled, int tickSeconds) {
    }

    public record Notifications(int httpTimeoutSeconds, String mailFrom) {
    }

    /** {@code pingLogDays <= 0} desativa a limpeza automática. */
    public record Retention(@DefaultValue("90") int pingLogDays) {
    }

    public record Limits(@DefaultValue("50") int maxMonitorsPerUser) {
    }
}
