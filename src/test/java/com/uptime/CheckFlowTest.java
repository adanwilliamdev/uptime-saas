package com.uptime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;

import com.uptime.dto.IncidentResponse;
import com.uptime.dto.MonitorRequest;
import com.uptime.dto.MonitorResponse;
import com.uptime.dto.PingLogResponse;
import com.uptime.service.CheckOutcome;
import com.uptime.service.CheckRecorder;
import com.uptime.service.CheckResult;
import com.uptime.service.CheckSpec;
import com.uptime.service.HttpChecker;
import com.uptime.service.MonitorCheckRunner;
import com.uptime.service.MonitorEvents;
import com.uptime.service.MonitorService;
import com.uptime.service.NotificationService;
import com.uptime.service.UserService;

/**
 * Lógica de identificação de monitores realmente offline (debounce anti-flapping),
 * notificações e publicação de eventos.
 */
class CheckFlowTest extends IntegrationTestBase {

    @Autowired UserService users;
    @Autowired MonitorService monitors;
    @Autowired CheckRecorder recorder;
    @Autowired MonitorCheckRunner runner;
    @Autowired MonitorEvents events;

    @MockBean HttpChecker httpChecker;
    @MockBean NotificationService notifications;

    private UUID userId;

    private MonitorResponse newMonitor(int failureThreshold) {
        userId = users.register("flow-" + UUID.randomUUID() + "@example.com", "supersecret123").getId();
        return monitors.create(userId, new MonitorRequest("serviço-teste", "https://example.com/health",
                30, 5, 200, true, failureThreshold, "https://hooks.example.com/x", null));
    }

    private static CheckResult down500() {
        return new CheckResult(500, 120, false, null);
    }

    private static CheckResult up200() {
        return new CheckResult(200, 80, true, null);
    }

    @Test
    void umaUnicaFalhaNaoAbreIncidenteComThreshold2() {
        MonitorResponse m = newMonitor(2);

        CheckOutcome outcome = recorder.record(m.id(), down500());

        assertThat(outcome.kind()).isEqualTo(CheckOutcome.Kind.NONE);
        MonitorResponse after = monitors.list(userId).get(0);
        assertThat(after.consecutiveFailures()).isEqualTo(1);
        assertThat(after.status()).isEqualTo("pending");
        assertThat(monitors.incidents(userId, m.id(), 10)).isEmpty();
        assertThat(monitors.logs(userId, m.id(), 24, 10)).hasSize(1);
    }

    @Test
    void falhasConsecutivasAbremIncidenteEMarcamOffline() {
        MonitorResponse m = newMonitor(2);

        recorder.record(m.id(), down500());
        CheckOutcome outcome = recorder.record(m.id(), down500());

        assertThat(outcome.kind()).isEqualTo(CheckOutcome.Kind.OPENED);
        assertThat(outcome.cause()).isEqualTo("HTTP 500 (esperado 200)");
        assertThat(monitors.list(userId).get(0).status()).isEqualTo("down");
        List<IncidentResponse> incidents = monitors.incidents(userId, m.id(), 10);
        assertThat(incidents).hasSize(1);
        assertThat(incidents.get(0).resolvedAt()).isNull();

        // novas falhas não abrem outro incidente
        assertThat(recorder.record(m.id(), down500()).kind()).isEqualTo(CheckOutcome.Kind.NONE);
        assertThat(monitors.incidents(userId, m.id(), 10)).hasSize(1);
    }

    @Test
    void recuperacaoResolveIncidenteNoPrimeiroSucesso() {
        MonitorResponse m = newMonitor(1);

        assertThat(recorder.record(m.id(), down500()).kind()).isEqualTo(CheckOutcome.Kind.OPENED);
        CheckOutcome outcome = recorder.record(m.id(), up200());

        assertThat(outcome.kind()).isEqualTo(CheckOutcome.Kind.RESOLVED);
        assertThat(monitors.list(userId).get(0).status()).isEqualTo("up");
        assertThat(monitors.incidents(userId, m.id(), 10).get(0).resolvedAt()).isNotNull();
    }

    @Test
    void falhaIsoladaEntreSucessosNaoDerrubaOMonitor() {
        MonitorResponse m = newMonitor(2);

        recorder.record(m.id(), up200());
        recorder.record(m.id(), down500());
        recorder.record(m.id(), up200());

        MonitorResponse after = monitors.list(userId).get(0);
        assertThat(after.status()).isEqualTo("up");
        assertThat(after.consecutiveFailures()).isZero();
        assertThat(monitors.incidents(userId, m.id(), 10)).isEmpty();
    }

    @Test
    void erroDeRedeUsaMensagemDeErroComoCausa() {
        MonitorResponse m = newMonitor(1);

        CheckOutcome outcome = recorder.record(m.id(),
                new CheckResult(null, 5000, false, "HttpTimeoutException: request timed out"));

        assertThat(outcome.kind()).isEqualTo(CheckOutcome.Kind.OPENED);
        assertThat(outcome.cause()).isEqualTo("HttpTimeoutException: request timed out");
        PingLogResponse log = monitors.logs(userId, m.id(), 24, 10).get(0);
        assertThat(log.statusCode()).isNull();
        assertThat(log.isUp()).isFalse();
    }

    @Test
    void flappingAlternadoComThreshold2NuncaAbreIncidente() {
        MonitorResponse m = newMonitor(2);

        for (int i = 0; i < 4; i++) {
            recorder.record(m.id(), down500());
            recorder.record(m.id(), up200());
        }

        assertThat(monitors.incidents(userId, m.id(), 10)).isEmpty();
        assertThat(monitors.list(userId).get(0).status()).isEqualTo("up");
    }

    @Test
    void quedaRecuperacaoEQuedaDeNovoAbreDoisIncidentes() {
        MonitorResponse m = newMonitor(2);

        recorder.record(m.id(), down500());
        assertThat(recorder.record(m.id(), down500()).kind()).isEqualTo(CheckOutcome.Kind.OPENED);
        assertThat(recorder.record(m.id(), up200()).kind()).isEqualTo(CheckOutcome.Kind.RESOLVED);
        recorder.record(m.id(), down500()); // 1 falha: ainda não derruba
        assertThat(monitors.list(userId).get(0).status()).isEqualTo("up");
        assertThat(recorder.record(m.id(), down500()).kind()).isEqualTo(CheckOutcome.Kind.OPENED);

        List<IncidentResponse> incidents = monitors.incidents(userId, m.id(), 10);
        assertThat(incidents).hasSize(2);
        assertThat(incidents).filteredOn(i -> i.resolvedAt() == null).hasSize(1);
    }

    @Test
    void trocarDeUrlZeraEstadoDoMonitor() {
        MonitorResponse m = newMonitor(1);
        recorder.record(m.id(), down500());
        assertThat(monitors.list(userId).get(0).status()).isEqualTo("down");

        monitors.update(userId, m.id(), new com.uptime.dto.MonitorUpdateRequest(
                null, "https://example.org/novo", null, null, null, null, null, null, null));

        MonitorResponse after = monitors.list(userId).get(0);
        assertThat(after.status()).isEqualTo("pending");
        assertThat(after.consecutiveFailures()).isZero();
    }

    @Test
    void monitorPausadoNaoRegistraChecagem() {
        MonitorResponse m = newMonitor(2);
        monitors.update(userId, m.id(), new com.uptime.dto.MonitorUpdateRequest(
                null, null, null, null, null, false, null, null, null));

        assertThat(recorder.record(m.id(), down500()).kind()).isEqualTo(CheckOutcome.Kind.NONE);
        assertThat(monitors.logs(userId, m.id(), 24, 10)).isEmpty();
    }

    @Test
    void runnerPublicaEventosENotificaAberturaEResolucao() {
        MonitorResponse m = newMonitor(1);
        List<MonitorEvents.Event> received = new ArrayList<>();
        Runnable unsubscribe = events.subscribe(received::add);
        try {
            when(httpChecker.check(any(CheckSpec.class))).thenReturn(down500());
            runner.run(m.id());

            verify(notifications).notify(eq(NotificationService.EventKind.OPENED), eq("serviço-teste"),
                    eq("https://example.com/health"), eq("https://hooks.example.com/x"), isNull(),
                    eq("HTTP 500 (esperado 200)"));
            assertThat(received).extracting(MonitorEvents.Event::type)
                    .contains(MonitorEvents.Type.CHECK, MonitorEvents.Type.INCIDENT_OPENED);

            when(httpChecker.check(any(CheckSpec.class))).thenReturn(up200());
            runner.run(m.id());

            verify(notifications).notify(eq(NotificationService.EventKind.RESOLVED), eq("serviço-teste"),
                    eq("https://example.com/health"), eq("https://hooks.example.com/x"), isNull(), isNull());
            assertThat(received).extracting(MonitorEvents.Event::type)
                    .contains(MonitorEvents.Type.INCIDENT_RESOLVED);
        } finally {
            unsubscribe.run();
        }
    }

    @Test
    void runnerIgnoraMonitorInexistente() {
        runner.run(UUID.randomUUID());
        verify(httpChecker, never()).check(any(CheckSpec.class));
    }
}
