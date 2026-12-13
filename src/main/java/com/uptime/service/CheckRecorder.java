package com.uptime.service;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.uptime.domain.Incident;
import com.uptime.domain.Monitor;
import com.uptime.domain.PingLog;
import com.uptime.repository.IncidentRepository;
import com.uptime.repository.MonitorRepository;
import com.uptime.repository.PingLogRepository;

/**
 * Registra o resultado de uma checagem e decide, de forma transacional, se o monitor
 * mudou de estado.
 *
 * <p>Identificação real de "offline": exige {@code failureThreshold} falhas consecutivas
 * antes de declarar queda (evita falso positivo por falha isolada). A recuperação é
 * reportada imediatamente no primeiro sucesso.
 */
@Service
public class CheckRecorder {

    private final MonitorRepository monitors;
    private final PingLogRepository pingLogs;
    private final IncidentRepository incidents;

    public CheckRecorder(MonitorRepository monitors, PingLogRepository pingLogs, IncidentRepository incidents) {
        this.monitors = monitors;
        this.pingLogs = pingLogs;
        this.incidents = incidents;
    }

    @Transactional
    public CheckOutcome record(UUID monitorId, CheckResult result) {
        Monitor monitor = monitors.findById(monitorId).orElse(null);
        if (monitor == null || !monitor.isActive()) {
            return CheckOutcome.none();
        }

        pingLogs.save(new PingLog(monitorId, result.statusCode(), result.latencyMs(), result.up(),
                result.errorMessage()));
        monitor.setLastCheckedAt(Instant.now());

        if (result.up()) {
            monitor.setConsecutiveFailures(0);
            monitor.setConsecutiveSuccesses(monitor.getConsecutiveSuccesses() + 1);
        } else {
            monitor.setConsecutiveSuccesses(0);
            monitor.setConsecutiveFailures(monitor.getConsecutiveFailures() + 1);
        }

        boolean becameDown = !result.up()
                && !Boolean.FALSE.equals(monitor.getLastStatus())
                && monitor.getConsecutiveFailures() >= monitor.getFailureThreshold();
        boolean becameUp = result.up() && !Boolean.TRUE.equals(monitor.getLastStatus());

        if (becameDown) {
            monitor.setLastStatus(false);
        } else if (becameUp) {
            monitor.setLastStatus(true);
        }

        Optional<Incident> open = incidents.findFirstByMonitorIdAndResolvedAtIsNullOrderByStartedAtDesc(monitorId);

        if (becameDown && open.isEmpty()) {
            String cause = result.errorMessage() != null
                    ? result.errorMessage()
                    : "HTTP " + result.statusCode() + " (esperado " + monitor.getExpectedStatusCode() + ")";
            Incident created = incidents.save(new Incident(monitorId, cause));
            return outcome(CheckOutcome.Kind.OPENED, monitor, created.getId(), cause);
        }
        if (becameUp && open.isPresent()) {
            open.get().resolve(Instant.now());
            return outcome(CheckOutcome.Kind.RESOLVED, monitor, open.get().getId(), null);
        }
        return CheckOutcome.none();
    }

    private static CheckOutcome outcome(CheckOutcome.Kind kind, Monitor m, UUID incidentId, String cause) {
        return new CheckOutcome(kind, incidentId, m.getId(), m.getUserId(), m.getName(), m.getUrl(),
                m.getNotifyWebhookUrl(), m.getNotifyEmail(), cause);
    }
}
