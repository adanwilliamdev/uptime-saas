package com.uptime.service;

import java.util.concurrent.TimeUnit;

import org.springframework.stereotype.Component;

import com.uptime.repository.IncidentRepository;
import com.uptime.repository.MonitorRepository;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;

/** Métricas Prometheus expostas em /metrics. */
@Component("uptimeAppMetrics")
public class UptimeMetrics {

    private final MeterRegistry registry;

    public UptimeMetrics(MeterRegistry registry, MonitorRepository monitors, IncidentRepository incidents) {
        this.registry = registry;
        Gauge.builder("uptime.monitors.up", monitors, MonitorRepository::countByActiveTrueAndLastStatusTrue)
                .description("Monitores ativos cujo último estado é 'up'").register(registry);
        Gauge.builder("uptime.monitors.down", monitors, MonitorRepository::countByActiveTrueAndLastStatusFalse)
                .description("Monitores ativos cujo último estado é 'down'").register(registry);
        Gauge.builder("uptime.monitors.paused", monitors, MonitorRepository::countByActiveFalse)
                .description("Monitores pausados").register(registry);
        Gauge.builder("uptime.open.incidents", incidents, IncidentRepository::countByResolvedAtIsNull)
                .description("Incidentes atualmente abertos").register(registry);
    }

    public void recordCheck(boolean up, double latencyMs) {
        registry.counter("uptime.checks", "result", up ? "up" : "down").increment();
        registry.timer("uptime.check.duration").record((long) (latencyMs * 1_000_000), TimeUnit.NANOSECONDS);
    }

    public void incidentOpened() {
        registry.counter("uptime.incidents.opened").increment();
    }

    public void incidentResolved() {
        registry.counter("uptime.incidents.resolved").increment();
    }

    public void notification(String channel, boolean success) {
        registry.counter("uptime.notifications.sent", "channel", channel,
                "outcome", success ? "success" : "failure").increment();
    }
}
