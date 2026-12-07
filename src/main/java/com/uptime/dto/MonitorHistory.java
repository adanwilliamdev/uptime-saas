package com.uptime.dto;

import java.util.List;
import java.util.UUID;

public record MonitorHistory(UUID monitorId, int bucketMinutes, int windowHours, List<HistoryBucket> buckets) {
}
