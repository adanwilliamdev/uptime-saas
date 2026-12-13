package com.uptime.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.UUID;

import com.uptime.domain.Monitor;

public record MonitorResponse(
        UUID id,
        UUID userId,
        String name,
        String url,
        int intervalSeconds,
        int timeoutSeconds,
        int expectedStatusCode,
        @JsonProperty("is_active") boolean isActive,
        int failureThreshold,
        String notifyWebhookUrl,
        String notifyEmail,
        Instant createdAt,
        int consecutiveFailures,
        int consecutiveSuccesses,
        Boolean lastStatus,
        Instant lastCheckedAt,
        String status,
        String httpMethod,
        String expectedKeyword) {

    public static MonitorResponse from(Monitor m) {
        return new MonitorResponse(m.getId(), m.getUserId(), m.getName(), m.getUrl(),
                m.getIntervalSeconds(), m.getTimeoutSeconds(), m.getExpectedStatusCode(), m.isActive(),
                m.getFailureThreshold(), m.getNotifyWebhookUrl(), m.getNotifyEmail(), m.getCreatedAt(),
                m.getConsecutiveFailures(), m.getConsecutiveSuccesses(), m.getLastStatus(),
                m.getLastCheckedAt(), m.status(), m.getHttpMethod(), m.getExpectedKeyword());
    }
}
