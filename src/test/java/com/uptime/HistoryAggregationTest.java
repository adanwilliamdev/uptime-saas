package com.uptime;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.uptime.dto.MonitorHistory;
import com.uptime.dto.MonitorRequest;
import com.uptime.dto.MonitorResponse;
import com.uptime.service.CheckRecorder;
import com.uptime.service.CheckResult;
import com.uptime.service.MonitorService;
import com.uptime.service.UserService;

/** history() agrega no PostgreSQL (date_bin + percentile_disc). */
class HistoryAggregationTest extends IntegrationTestBase {

    @Autowired UserService users;
    @Autowired MonitorService monitors;
    @Autowired CheckRecorder recorder;

    @Test
    void agregaTotalSucessosMediaEP95NoBanco() {
        UUID userId = users.register("hist-" + UUID.randomUUID() + "@example.com", "supersecret123").getId();
        MonitorResponse m = monitors.create(userId, new MonitorRequest("m", "https://example.com", 30, 5, 200, true,
                10, null, null));

        for (int i = 1; i <= 20; i++) {
            recorder.record(m.id(), new CheckResult(200, i * 10.0, true, null)); // 10..200 ms
        }
        recorder.record(m.id(), new CheckResult(500, 999, false, null));
        recorder.record(m.id(), new CheckResult(500, 999, false, null));

        MonitorHistory history = monitors.history(userId, m.id(), 2, 60);

        long total = history.buckets().stream().mapToLong(b -> b.totalChecks()).sum();
        long up = history.buckets().stream().mapToLong(b -> b.upChecks()).sum();
        assertThat(total).isEqualTo(22);
        assertThat(up).isEqualTo(20);
        var bucket = history.buckets().stream().filter(b -> b.totalChecks() == 22).findFirst().orElseThrow();
        assertThat(bucket.avgLatencyMs()).isEqualTo(105.0);   // média só dos sucessos
        assertThat(bucket.p95LatencyMs()).isEqualTo(190.0);   // nearest-rank: ceil(20*0.95)=19º valor
    }

    @Test
    void monitorSemChecagensRetornaSerieVazia() {
        UUID userId = users.register("hist2-" + UUID.randomUUID() + "@example.com", "supersecret123").getId();
        MonitorResponse m = monitors.create(userId, new MonitorRequest("m", "https://example.com", 30, 5, 200, true,
                2, null, null));

        assertThat(monitors.history(userId, m.id(), 24, 15).buckets()).isEmpty();
    }
}
