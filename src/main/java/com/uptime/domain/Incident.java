package com.uptime.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "incidents")
public class Incident {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "monitor_id", nullable = false)
    private UUID monitorId;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt = Instant.now();

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(length = 2000)
    private String cause;

    @Column(nullable = false)
    private boolean notified = false;

    /** Alerta de resolução entregue? (true por padrão; vira false quando o incidente é resolvido.) */
    @Column(name = "resolved_notified", nullable = false)
    private boolean resolvedNotified = true;

    @Column(name = "notify_attempts", nullable = false)
    private int notifyAttempts = 0;

    @Column(name = "last_notify_attempt_at")
    private Instant lastNotifyAttemptAt;

    protected Incident() {
    }

    public Incident(UUID monitorId, String cause) {
        this.monitorId = monitorId;
        this.cause = cause == null || cause.length() <= 2000 ? cause : cause.substring(0, 2000);
    }

    public UUID getId() { return id; }
    public UUID getMonitorId() { return monitorId; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(Instant resolvedAt) { this.resolvedAt = resolvedAt; }
    public String getCause() { return cause; }
    public boolean isNotified() { return notified; }
    public void setNotified(boolean notified) { this.notified = notified; }
    public boolean isResolvedNotified() { return resolvedNotified; }
    public void setResolvedNotified(boolean resolvedNotified) { this.resolvedNotified = resolvedNotified; }
    public int getNotifyAttempts() { return notifyAttempts; }
    public Instant getLastNotifyAttemptAt() { return lastNotifyAttemptAt; }

    /** Marca o incidente como resolvido; o alerta de resolução fica pendente até ser entregue. */
    public void resolve(Instant when) {
        this.resolvedAt = when;
        this.resolvedNotified = false;
        this.notifyAttempts = 0; // nova fase de entrega: o alerta de resolução tem tentativas próprias
        this.lastNotifyAttemptAt = null;
    }
}
