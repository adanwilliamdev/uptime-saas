package com.uptime.dto;

import java.time.Instant;

public record HistoryBucket(
        Instant bucketStart,
        int totalChecks,
        int upChecks,
        double uptimePercent,
        double avgLatencyMs,
        double p95LatencyMs) {
}
