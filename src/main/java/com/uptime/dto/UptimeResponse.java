package com.uptime.dto;

public record UptimeResponse(
        String monitorId,
        int windowDays,
        long totalChecks,
        long successfulChecks,
        double uptimePercent,
        double avgLatencyMs) {
}
