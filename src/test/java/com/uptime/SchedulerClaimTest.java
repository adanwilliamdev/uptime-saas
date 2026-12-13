package com.uptime;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.uptime.dto.MonitorRequest;
import com.uptime.dto.MonitorResponse;
import com.uptime.dto.MonitorUpdateRequest;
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

    /** Drena todos os monitores devidos no instante dado, para isolar o estado entre testes. */
    private void drainDue(Instant now) {
        while (!claims.claimDue(now, 1000).isEmpty()) {
            // avança o instante para não ficar pegando os mesmos
            now = now.plusSeconds(1);
        }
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
        monitors.update(userId, m.id(), new MonitorUpdateRequest(
                null, null, null, null, null, false, null, null, null));

        assertThat(claims.claimDue(Instant.now(), 1000)).doesNotContain(m.id());
    }

    @Test
    void reativarMonitorFazVencerImediatamente() {
        MonitorResponse m = newMonitor(3600);
        UUID userId = m.userId();
        Instant now = Instant.now();
        assertThat(claims.claimDue(now, 1000)).contains(m.id());

        monitors.update(userId, m.id(), new MonitorUpdateRequest(
                null, null, null, null, null, false, null, null, null));
        monitors.update(userId, m.id(), new MonitorUpdateRequest(
                null, null, null, null, null, true, null, null, null));

        assertThat(claims.claimDue(now.plusSeconds(1), 1000)).contains(m.id());
    }

    @Test
    void doisWorkersConcorrentesRecebemConjuntosDisjuntos() throws Exception {
        // Estado global do banco é compartilhado entre os testes da suíte.
        // Antes de montar o cenário, drena o que já está devido para que
        // os 6 monitores abaixo sejam os únicos "claimáveis" no instante now.
        Instant now = Instant.now();
        drainDue(now);

        for (int i = 0; i < 6; i++) {
            newMonitor(30);
        }

        var pool = Executors.newFixedThreadPool(2);
        try {
            // Cada worker pede no máximo 3 (metade de 6). Com limite alto, o primeiro a chegar
            // levaria todos os monitores e o segundo receberia vazio: comportamento correto do
            // claim, mas que tornaria o teste dependente de timing.
            Future<List<UUID>> fa = pool.submit(() -> claims.claimDue(now, 3));
            Future<List<UUID>> fb = pool.submit(() -> claims.claimDue(now, 3));

            List<UUID> first = fa.get();
            List<UUID> second = fb.get();

            // Asserções claras primeiro: sem isso, AssertJ lança
            // IllegalArgumentException em vez de falha legível quando há vazio.
            assertThat(first).hasSize(3);
            assertThat(second).hasSize(3);
            assertThat(first).doesNotContainAnyElementsOf(second);

            // Invariante forte: os 6 monitores devidos foram reivindicados
            // exatamente uma vez, distribuídos entre os dois workers.
            assertThat(first.size() + second.size())
                    .as("todos os monitores devidos devem ser reivindicados exatamente uma vez")
                    .isEqualTo(6);
        } finally {
            pool.shutdownNow();
        }
    }
}
