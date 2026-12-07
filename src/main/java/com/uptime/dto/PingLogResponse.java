package com.uptime.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Instant;
import java.util.UUID;

import com.uptime.domain.PingLog;

public record PingLogResponse(
        Long id,
        UUID monitorId,
        Integer statusCode,
        double responseTimeMs,
        @JsonProperty("is_up") boolean isUp,
        String errorMessage,
        Instant createdAt) {

    public static PingLogResponse from(PingLog p) {
        return new PingLogResponse(p.getId(), p.getMonitorId(), p.getStatusCode(), p.getResponseTimeMs(),
                p.isUp(), p.getErrorMessage(), p.getCreatedAt());
    }
}
