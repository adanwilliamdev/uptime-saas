package com.uptime.dto;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import com.uptime.domain.Incident;

/** {@code durationSeconds}: duração total (se em andamento, até agora); {@code ongoing}: ainda não resolvido. */
public record IncidentResponse(UUID id, UUID monitorId, Instant startedAt, Instant resolvedAt, String cause,
                               long durationSeconds, boolean ongoing) {

    public static IncidentResponse from(Incident i) {
        boolean ongoing = i.getResolvedAt() == null;
        Instant end = ongoing ? Instant.now() : i.getResolvedAt();
        long seconds = Math.max(0, Duration.between(i.getStartedAt(), end).getSeconds());
        return new IncidentResponse(i.getId(), i.getMonitorId(), i.getStartedAt(), i.getResolvedAt(), i.getCause(),
                seconds, ongoing);
    }
}
