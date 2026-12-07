package com.uptime;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.uptime.domain.Monitor;
import com.uptime.service.DueTracker;

/** Testes do agendamento com múltiplos intervalos de monitoramento. */
class DueTrackerTest {

    private static final long SECOND = 1_000_000_000L;

    private static Monitor monitor(int intervalSeconds) {
        Monitor m = new Monitor(UUID.randomUUID(), "m" + intervalSeconds, "https://example.com");
        ReflectionTestUtils.setField(m, "id", UUID.randomUUID());
        m.setIntervalSeconds(intervalSeconds);
        return m;
    }

    @Test
    void monitorNovoESempreDevidoNaPrimeiraRodada() {
        DueTracker tracker = new DueTracker();
        Monitor fast = monitor(30);
        Monitor slow = monitor(3600);

        assertThat(tracker.due(List.of(fast, slow), 1_000 * SECOND)).containsExactlyInAnyOrder(fast, slow);
    }

    @Test
    void respeitaIntervaloIndividualDeCadaMonitor() {
        DueTracker tracker = new DueTracker();
        Monitor fast = monitor(10);
        Monitor slow = monitor(3600);
        long base = 1_000 * SECOND;

        tracker.due(List.of(fast, slow), base);

        // 15s depois: só o monitor de 10s deve vencer de novo.
        assertThat(tracker.due(List.of(fast, slow), base + 15 * SECOND)).containsExactly(fast);
        // logo em seguida ninguém venceu
        assertThat(tracker.due(List.of(fast, slow), base + 16 * SECOND)).isEmpty();
    }

    @Test
    void monitorLiberadoEDevidoNovamenteNoProximoTick() {
        DueTracker tracker = new DueTracker();
        Monitor m = monitor(3600);
        long now = 5_000 * SECOND;

        tracker.due(List.of(m), now);
        tracker.release(m.getId());

        assertThat(tracker.due(List.of(m), now + SECOND)).containsExactly(m);
    }

    @Test
    void monitoresRemovidosOuPausadosSaemDoControle() {
        DueTracker tracker = new DueTracker();
        Monitor m = monitor(3600);
        long now = 5_000 * SECOND;

        tracker.due(List.of(m), now);
        tracker.due(List.of(), now + SECOND); // saiu da lista de ativos

        // ao voltar, é tratado como novo (devido imediatamente)
        assertThat(tracker.due(List.of(m), now + 2 * SECOND)).containsExactly(m);
    }
}
