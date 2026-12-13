package com.uptime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;

import com.uptime.domain.Incident;
import com.uptime.dto.MonitorRequest;
import com.uptime.dto.MonitorResponse;
import com.uptime.repository.IncidentRepository;
import com.uptime.service.CheckRecorder;
import com.uptime.service.CheckResult;
import com.uptime.service.IncidentNotifier;
import com.uptime.service.NotificationService;
import com.uptime.service.NotificationService.EventKind;
import com.uptime.service.MonitorService;
import com.uptime.service.UserService;

/** Notificações que falharam são reenviadas e o estado de entrega fica no banco. */
class IncidentRetryTest extends IntegrationTestBase {

    @Autowired UserService users;
    @Autowired MonitorService monitors;
    @Autowired CheckRecorder recorder;
    @Autowired IncidentNotifier notifier;
    @Autowired IncidentRepository incidents;

    @MockBean NotificationService notifications;

    private UUID userId;

    @BeforeEach
    void resetMock() {
        reset(notifications);
    }

    private MonitorResponse monitorWithOpenIncident() {
        userId = users.register("retry-" + UUID.randomUUID() + "@example.com", "supersecret123").getId();
        MonitorResponse m = monitors.create(userId, new MonitorRequest("api-" + UUID.randomUUID(), "https://example.com", 30, 5, 200,
                true, 1, "https://hooks.example.com/x", null));
        recorder.record(m.id(), new CheckResult(500, 100, false, null));
        return m;
    }

    private Incident incidentOf(MonitorResponse m) {
        return incidents.findByMonitorIdOrderByStartedAtDesc(m.id(), org.springframework.data.domain.PageRequest.of(0, 1))
                .get(0);
    }

    @Test
    void entregaQueFalhaFicaPendenteEOkMarcaComoNotificado() {
        MonitorResponse m = monitorWithOpenIncident();
        Incident incident = incidentOf(m);
        when(notifications.notify(any(), anyString(), anyString(), any(), any(), any())).thenReturn(false);

        notifier.deliver(EventKind.OPENED, incident.getId(), m.name(), "https://example.com",
                "https://hooks.example.com/x", null, "HTTP 500");

        Incident after = incidentOf(m);
        assertThat(after.isNotified()).isFalse();
        assertThat(after.getNotifyAttempts()).isEqualTo(1);

        // sucesso numa nova entrega
        when(notifications.notify(any(), anyString(), anyString(), any(), any(), any())).thenReturn(true);
        notifier.deliver(EventKind.OPENED, incident.getId(), m.name(), "https://example.com",
                "https://hooks.example.com/x", null, "HTTP 500");
        assertThat(incidentOf(m).isNotified()).isTrue();
    }

    @Test
    void retryReenviaAposOBackoffENaoAntes() {
        MonitorResponse m = monitorWithOpenIncident();
        Incident incident = incidentOf(m);
        when(notifications.notify(any(), anyString(), anyString(), any(), any(), any())).thenReturn(false);
        notifier.deliver(EventKind.OPENED, incident.getId(), m.name(), "https://example.com",
                "https://hooks.example.com/x", null, "HTTP 500");

        // logo em seguida: ainda no backoff, nada é reenviado para este incidente
        assertThat(incidentOf(m).getNotifyAttempts()).isEqualTo(1);
        notifier.retryPending();
        assertThat(incidentOf(m).getNotifyAttempts()).isEqualTo(1);

        // passado o backoff (simulado recuando a última tentativa), reenvia e marca como entregue
        incidents.registerAttempt(incident.getId(), Instant.now().minusSeconds(3600)); // última tentativa antiga
        when(notifications.notify(any(), anyString(), anyString(), any(), any(), any())).thenReturn(true);
        notifier.retryPending();

        verify(notifications).notify(eq(EventKind.OPENED), eq(m.name()), eq("https://example.com"),
                eq("https://hooks.example.com/x"), isNull(), eq("HTTP 500"));
        assertThat(incidentOf(m).isNotified()).isTrue();
    }

    @Test
    void alertaDeAberturaDeIncidenteJaResolvidoNaoEReenviado() {
        MonitorResponse m = monitorWithOpenIncident();
        recorder.record(m.id(), new CheckResult(200, 80, true, null)); // resolve
        reset(notifications);

        notifier.retryPending();

        verify(notifications, never()).notify(eq(EventKind.OPENED), eq(m.name()), anyString(), any(), any(), any());
        assertThat(incidentOf(m).isNotified()).isTrue(); // descartado como obsoleto
    }

    @Test
    void resolucaoNaoEntreguePermaneceNoBancoEESeraReenviada() {
        MonitorResponse m = monitorWithOpenIncident();
        recorder.record(m.id(), new CheckResult(200, 80, true, null));

        Incident resolved = incidentOf(m);
        assertThat(resolved.getResolvedAt()).isNotNull();
        assertThat(resolved.isResolvedNotified()).isFalse();

        when(notifications.notify(any(), anyString(), anyString(), any(), any(), any())).thenReturn(true);
        notifier.retryPending();

        verify(notifications).notify(eq(EventKind.RESOLVED), eq(m.name()), eq("https://example.com"),
                eq("https://hooks.example.com/x"), isNull(), isNull());
        assertThat(incidentOf(m).isResolvedNotified()).isTrue();
    }
}
