package com.uptime.service;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.uptime.domain.Incident;
import com.uptime.domain.Monitor;
import com.uptime.repository.IncidentRepository;
import com.uptime.repository.MonitorRepository;
import com.uptime.service.NotificationService.EventKind;

/**
 * Entrega os alertas de incidente e controla o estado de entrega no banco
 * ({@code incidents.notified}, {@code resolved_notified}, {@code notify_attempts}).
 * Alertas que falham são reenviados por {@link #retryPending()} com backoff exponencial
 * (2, 4, 8, 16 e 30 min) e no máximo {@value #MAX_ATTEMPTS} tentativas, o que também limita
 * a frequência de repetição do mesmo alerta.
 */
@Service
public class IncidentNotifier {

    public static final int MAX_ATTEMPTS = 5;
    private static final Duration LOOKBACK = Duration.ofHours(24);
    private static final Duration MAX_BACKOFF = Duration.ofMinutes(30);

    private static final Logger log = LoggerFactory.getLogger(IncidentNotifier.class);

    private final NotificationService notifications;
    private final IncidentRepository incidents;
    private final MonitorRepository monitors;

    public IncidentNotifier(NotificationService notifications, IncidentRepository incidents,
                            MonitorRepository monitors) {
        this.notifications = notifications;
        this.incidents = incidents;
        this.monitors = monitors;
    }

    /** Primeira tentativa de entrega (chamada logo após a checagem que mudou o estado). */
    public void deliver(EventKind kind, UUID incidentId, String name, String url,
                        String webhookUrl, String email, String cause) {
        if (incidentId != null) {
            incidents.registerAttempt(incidentId, Instant.now());
        }
        send(kind, incidentId, name, url, webhookUrl, email, cause);
    }

    /** Reenvia alertas pendentes. Retorna quantos foram tentados nesta rodada. */
    public int retryPending() {
        Instant now = Instant.now();
        incidents.skipStaleOpened();
        int attempted = 0;
        for (Incident i : incidents.pendingOpened(now.minus(LOOKBACK), MAX_ATTEMPTS)) {
            attempted += retry(EventKind.OPENED, i, now) ? 1 : 0;
        }
        for (Incident i : incidents.pendingResolved(now.minus(LOOKBACK), MAX_ATTEMPTS)) {
            attempted += retry(EventKind.RESOLVED, i, now) ? 1 : 0;
        }
        return attempted;
    }

    private boolean retry(EventKind kind, Incident incident, Instant now) {
        Instant notBefore = now.minus(backoff(incident.getNotifyAttempts()));
        if (incidents.claimAttempt(incident.getId(), now, notBefore) == 0) {
            return false; // ainda no backoff, ou outra instância já assumiu esta tentativa
        }
        Monitor m = monitors.findById(incident.getMonitorId()).orElse(null);
        if (m == null) {
            return false;
        }
        log.info("Reenviando alerta {} do incidente {} (tentativa {})", kind, incident.getId(),
                incident.getNotifyAttempts() + 1);
        send(kind, incident.getId(), m.getName(), m.getUrl(), m.getNotifyWebhookUrl(), m.getNotifyEmail(),
                kind == EventKind.OPENED ? incident.getCause() : null);
        return true;
    }

    private void send(EventKind kind, UUID incidentId, String name, String url,
                      String webhookUrl, String email, String cause) {
        boolean delivered = notifications.notify(kind, name, url, webhookUrl, email, cause);
        if (delivered && incidentId != null) {
            if (kind == EventKind.OPENED) {
                incidents.markOpenedNotified(incidentId);
            } else {
                incidents.markResolvedNotified(incidentId);
            }
        }
    }

    static Duration backoff(int attemptsSoFar) {
        long minutes = 1L << Math.min(Math.max(attemptsSoFar, 1), 10); // 2, 4, 8, ...
        Duration d = Duration.ofMinutes(minutes);
        return d.compareTo(MAX_BACKOFF) > 0 ? MAX_BACKOFF : d;
    }
}
