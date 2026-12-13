package com.uptime;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.uptime.dto.MonitorRequest;
import com.uptime.dto.MonitorResponse;
import com.uptime.repository.MonitorRepository;
import com.uptime.service.MonitorClaimService;
import com.uptime.service.MonitorService;
import com.uptime.service.UserService;

/** Agendamento no banco: SELECT ... FOR UPDATE SKIP LOCKED + next_check_at. */
class SchedulerClaimTest extends IntegrationTestBase {

    @Autowired UserService users;
    @Autowired MonitorService monitors;
    @Autowired MonitorClaimService claims;
    @Autowired MonitorRepository monitorRepository;

    private MonitorResponse newMonitor(int interval) {
        UUID userId = users.register("claim-" + UUID.randomUUID() + "@example.com", "supersecret123").getId();
        return monitors.create(userId, new MonitorRequest("m", "https://example.com", interval, 5, 200, true, 2,
                null, null));
    }

    @Test
    void monitorNovoEDevidoUmaVezEDepoisSoQuandoOIntervaloPassar() {
        MonitorResponse m = newMonitor(30);
        Instant now = Instant.now();

        assertThat(claims.claimDue(now, 1000)).contains(m.id());
        // já reivindicado: ninguém mais o recebe até next_check_at
        assertThat(claims.claimDue(now.plusSeconds(1), 1000)).doesNotContain(m.id());
        assertThat(claims.claimDue(now.plusSeconds(10), 1000)).doesNotContain(m.id());
        // depois do intervalo, volta a vencer
        assertThat(claims.claimDue(now.plusSeconds(31), 1000)).contains(m.id());
    }

    @Test
    void monitorPausadoNaoEReivindicado() {
        MonitorResponse m = newMonitor(30);
        UUID userId = m.userId();
        monitors.update(userId, m.id(), new com.uptime.dto.MonitorUpdateRequest(
                null, null, null, null, null, false, null, null, null));

        assertThat(claims.claimDue(Instant.now(), 1000)).doesNotContain(m.id());
    }

    @Test
    void reativarMonitorFazVencerImediatamente() {
        MonitorResponse m = newMonitor(3600);
        UUID userId = m.userId();
        Instant now = Instant.now();
        assertThat(claims.claimDue(now, 1000)).contains(m.id());

        monitors.update(userId, m.id(), new com.uptime.dto.MonitorUpdateRequest(
                null, null, null, null, null, false, null, null, null));
        monitors.update(userId, m.id(), new com.uptime.dto.MonitorUpdateRequest(
                null, null, null, null, null, true, null, null, null));

        assertThat(claims.claimDue(now.plusSeconds(1), 1000)).contains(m.id());
    }

    @Test
    void doisWorkersConcorrentesRecebemConjuntosDisjuntos() throws Exception {
        for (int i = 0; i < 6; i++) {
            newMonitor(30);
        }
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            Instant now = Instant.now();
            var a = pool.submit(() -> claims.claimDue(now, 1000));
            var b = pool.submit(() -> claims.claimDue(now, 1000));
            List<UUID> first = a.get();
            List<UUID> second = b.get();

            assertThat(first).doesNotContainAnyElementsOf(second);
        } finally {
            pool.shutdownNow();
        }
    }
}
