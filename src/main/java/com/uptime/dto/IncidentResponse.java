package com.uptime.dto;

import java.time.Instant;
import java.util.UUID;

import com.uptime.domain.Incident;

public record IncidentResponse(UUID id, UUID monitorId, Instant startedAt, Instant resolvedAt, String cause) {

    public static IncidentResponse from(Incident i) {
        return new IncidentResponse(i.getId(), i.getMonitorId(), i.getStartedAt(), i.getResolvedAt(), i.getCause());
    }
}
