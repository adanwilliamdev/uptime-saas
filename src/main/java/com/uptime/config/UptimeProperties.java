package com.uptime.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "uptime")
public record UptimeProperties(Security security, Scheduler scheduler, Notifications notifications) {

    public record Security(String secretKey, int accessTokenExpireMinutes) {
    }

    public record Scheduler(boolean enabled, int tickSeconds) {
    }

    public record Notifications(int httpTimeoutSeconds, String mailFrom) {
    }
}
