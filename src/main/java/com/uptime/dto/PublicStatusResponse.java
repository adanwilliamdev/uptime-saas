package com.uptime.dto;

import java.time.Instant;
import java.util.List;

/**
 * Visão pública de uma página de status. Propositalmente NÃO inclui URL monitorada, webhook,
 * e-mail nem a causa técnica dos incidentes: esses dados podem revelar infraestrutura interna.
 */
public record PublicStatusResponse(
        String title,
        /** operational | partial_outage | major_outage | unknown */
        String overall,
        Instant generatedAt,
        int uptimeWindowDays,
        List<Component> components,
        List<Incident> incidents) {

    /** Um monitor exibido. {@code status}: up | down | pending | paused. */
    public record Component(String name, String status, Double uptimePercent, Double avgLatencyMs) {
    }

    public record Incident(String component, Instant startedAt, Instant resolvedAt, long durationSeconds) {
    }
}
