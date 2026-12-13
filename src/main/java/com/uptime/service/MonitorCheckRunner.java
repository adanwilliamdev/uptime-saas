package com.uptime.service;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.uptime.domain.Monitor;
import com.uptime.repository.MonitorRepository;

/**
 * Orquestra uma checagem: faz a requisição HTTP (fora de transação), registra o resultado,
 * publica eventos em tempo real e dispara notificações.
 */
@Service
public class MonitorCheckRunner {

    private static final Logger log = LoggerFactory.getLogger(MonitorCheckRunner.class);

    private final MonitorRepository monitors;
    private final HttpChecker httpChecker;
    private final CheckRecorder recorder;
    private final IncidentNotifier notifier;
    private final MonitorEvents events;
    private final UptimeMetrics metrics;

    public MonitorCheckRunner(MonitorRepository monitors, HttpChecker httpChecker, CheckRecorder recorder,
                              IncidentNotifier notifier, MonitorEvents events, UptimeMetrics metrics) {
        this.monitors = monitors;
        this.httpChecker = httpChecker;
        this.recorder = recorder;
        this.notifier = notifier;
        this.events = events;
        this.metrics = metrics;
    }

    public void run(UUID monitorId) {
        Monitor monitor = monitors.findById(monitorId).orElse(null);
        if (monitor == null || !monitor.isActive()) {
            return;
        }

        CheckResult result = httpChecker.check(new CheckSpec(monitor.getUrl(), monitor.getTimeoutSeconds(),
                monitor.getExpectedStatusCode(), monitor.getHttpMethod(), monitor.getExpectedKeyword()));
        log.info("Checagem do monitor {}: {} (status={}, {}ms)", monitor.getName(),
                result.up() ? "up" : "down", result.statusCode(), Math.round(result.latencyMs()));
        metrics.recordCheck(result.up(), result.latencyMs());

        CheckOutcome outcome = recorder.record(monitorId, result);

        events.publish(new MonitorEvents.Event(MonitorEvents.Type.CHECK, monitor.getUserId(), monitorId,
                monitor.getName(), null));

        switch (outcome.kind()) {
            case OPENED -> {
                metrics.incidentOpened();
                log.warn("Incidente aberto para monitor {}: {}", outcome.monitorName(), outcome.cause());
                events.publish(new MonitorEvents.Event(MonitorEvents.Type.INCIDENT_OPENED, outcome.userId(),
                        monitorId, outcome.monitorName(), outcome.cause()));
                notifier.deliver(NotificationService.EventKind.OPENED, outcome.incidentId(), outcome.monitorName(),
                        outcome.monitorUrl(), outcome.webhookUrl(), outcome.email(), outcome.cause());
            }
            case RESOLVED -> {
                metrics.incidentResolved();
                log.info("Incidente resolvido para monitor {}", outcome.monitorName());
                events.publish(new MonitorEvents.Event(MonitorEvents.Type.INCIDENT_RESOLVED, outcome.userId(),
                        monitorId, outcome.monitorName(), null));
                notifier.deliver(NotificationService.EventKind.RESOLVED, outcome.incidentId(), outcome.monitorName(),
                        outcome.monitorUrl(), outcome.webhookUrl(), outcome.email(), null);
            }
            case NONE -> { }
        }
    }
}
