package com.uptime.service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.uptime.domain.Monitor;
import com.uptime.dto.HistoryBucket;
import com.uptime.dto.IncidentResponse;
import com.uptime.dto.MonitorHistory;
import com.uptime.dto.MonitorRequest;
import com.uptime.dto.MonitorResponse;
import com.uptime.dto.MonitorUpdateRequest;
import com.uptime.dto.PingLogResponse;
import com.uptime.dto.UptimeResponse;
import com.uptime.repository.IncidentRepository;
import com.uptime.repository.MonitorRepository;
import com.uptime.repository.PingLogRepository;

@Service
public class MonitorService {

    private final MonitorRepository monitors;
    private final PingLogRepository pingLogs;
    private final IncidentRepository incidents;

    public MonitorService(MonitorRepository monitors, PingLogRepository pingLogs, IncidentRepository incidents) {
        this.monitors = monitors;
        this.pingLogs = pingLogs;
        this.incidents = incidents;
    }

    private Monitor owned(UUID userId, UUID monitorId) {
        return monitors.findByIdAndUserId(monitorId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Monitor não encontrado"));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    @Transactional(readOnly = true)
    public List<MonitorResponse> list(UUID userId) {
        return monitors.findByUserIdOrderByCreatedAtDesc(userId).stream().map(MonitorResponse::from).toList();
    }

    @Transactional
    public MonitorResponse create(UUID userId, MonitorRequest r) {
        Monitor m = new Monitor(userId, r.name().trim(), r.url().trim());
        if (r.intervalSeconds() != null) m.setIntervalSeconds(r.intervalSeconds());
        if (r.timeoutSeconds() != null) m.setTimeoutSeconds(r.timeoutSeconds());
        if (r.expectedStatusCode() != null) m.setExpectedStatusCode(r.expectedStatusCode());
        if (r.isActive() != null) m.setActive(r.isActive());
        if (r.failureThreshold() != null) m.setFailureThreshold(r.failureThreshold());
        m.setNotifyWebhookUrl(blankToNull(r.notifyWebhookUrl()));
        m.setNotifyEmail(blankToNull(r.notifyEmail()));
        return MonitorResponse.from(monitors.save(m));
    }

    @Transactional
    public MonitorResponse update(UUID userId, UUID monitorId, MonitorUpdateRequest r) {
        Monitor m = owned(userId, monitorId);
        if (r.name() != null) m.setName(r.name().trim());
        if (r.url() != null) m.setUrl(r.url().trim());
        if (r.intervalSeconds() != null) m.setIntervalSeconds(r.intervalSeconds());
        if (r.timeoutSeconds() != null) m.setTimeoutSeconds(r.timeoutSeconds());
        if (r.expectedStatusCode() != null) m.setExpectedStatusCode(r.expectedStatusCode());
        if (r.isActive() != null) m.setActive(r.isActive());
        if (r.failureThreshold() != null) m.setFailureThreshold(r.failureThreshold());
        if (r.notifyWebhookUrl() != null) m.setNotifyWebhookUrl(blankToNull(r.notifyWebhookUrl()));
        if (r.notifyEmail() != null) m.setNotifyEmail(blankToNull(r.notifyEmail()));
        return MonitorResponse.from(m);
    }

    @Transactional
    public void delete(UUID userId, UUID monitorId) {
        Monitor m = owned(userId, monitorId);
        pingLogs.deleteByMonitorId(monitorId);
        incidents.deleteByMonitorId(monitorId);
        monitors.delete(m);
    }

    @Transactional(readOnly = true)
    public List<PingLogResponse> logs(UUID userId, UUID monitorId, int hours, int limit) {
        owned(userId, monitorId);
        Instant since = Instant.now().minus(Duration.ofHours(hours));
        return pingLogs.findByMonitorIdAndCreatedAtGreaterThanEqualOrderByCreatedAtDesc(
                monitorId, since, PageRequest.of(0, limit)).stream().map(PingLogResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public UptimeResponse uptime(UUID userId, UUID monitorId, int days) {
        owned(userId, monitorId);
        Instant since = Instant.now().minus(Duration.ofDays(days));
        long total = pingLogs.countByMonitorIdAndCreatedAtGreaterThanEqual(monitorId, since);
        long up = pingLogs.countByMonitorIdAndCreatedAtGreaterThanEqualAndUpTrue(monitorId, since);
        Double avg = pingLogs.averageLatencyOfSuccessful(monitorId, since);
        double pct = total > 0 ? (double) up / total * 100.0 : 0.0;
        return new UptimeResponse(monitorId.toString(), days, total, up,
                round(pct, 3), round(avg == null ? 0.0 : avg, 2));
    }

    /** Série histórica agregada em buckets, para gráficos de disponibilidade e latência. */
    @Transactional(readOnly = true)
    public MonitorHistory history(UUID userId, UUID monitorId, int hours, int bucketMinutes) {
        owned(userId, monitorId);
        Instant since = Instant.now().minus(Duration.ofHours(hours));
        long bucketMillis = Duration.ofMinutes(bucketMinutes).toMillis();

        Map<Long, List<double[]>> buckets = new TreeMap<>(); // índice -> [up(1/0), latência]
        for (Object[] row : pingLogs.series(monitorId, since)) {
            Instant createdAt = (Instant) row[0];
            boolean up = (Boolean) row[1];
            double latency = ((Number) row[2]).doubleValue();
            long index = Duration.between(since, createdAt).toMillis() / bucketMillis;
            buckets.computeIfAbsent(index, k -> new ArrayList<>()).add(new double[] {up ? 1 : 0, latency});
        }

        List<HistoryBucket> result = new ArrayList<>();
        for (Map.Entry<Long, List<double[]>> e : buckets.entrySet()) {
            List<double[]> entries = e.getValue();
            int total = entries.size();
            int upCount = (int) entries.stream().filter(x -> x[0] == 1).count();
            List<Double> latencies = new ArrayList<>(entries.stream().filter(x -> x[0] == 1).map(x -> x[1]).toList());
            Collections.sort(latencies);
            double avg = latencies.isEmpty() ? 0.0 : latencies.stream().mapToDouble(Double::doubleValue).sum() / latencies.size();
            double p95 = 0.0;
            if (!latencies.isEmpty()) {
                int idx = (int) (latencies.size() * 0.95) - 1;
                if (idx < 0) idx += latencies.size();
                p95 = latencies.get(Math.max(0, idx));
            }
            Instant bucketStart = since.plusMillis(e.getKey() * bucketMillis);
            result.add(new HistoryBucket(bucketStart, total, upCount,
                    round(total > 0 ? (double) upCount / total * 100.0 : 0.0, 2), round(avg, 2), round(p95, 2)));
        }
        return new MonitorHistory(monitorId, bucketMinutes, hours, result);
    }

    @Transactional(readOnly = true)
    public List<IncidentResponse> incidents(UUID userId, UUID monitorId, int limit) {
        owned(userId, monitorId);
        return incidents.findByMonitorIdOrderByStartedAtDesc(monitorId, PageRequest.of(0, limit))
                .stream().map(IncidentResponse::from).toList();
    }

    private static double round(double v, int places) {
        double f = Math.pow(10, places);
        return Math.round(v * f) / f;
    }
}
