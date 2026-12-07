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
@Table(name = "ping_logs")
public class PingLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "monitor_id", nullable = false)
    private UUID monitorId;

    @Column(name = "status_code")
    private Integer statusCode;

    @Column(name = "response_time_ms", nullable = false)
    private double responseTimeMs;

    @Column(name = "is_up", nullable = false)
    private boolean up;

    @Column(name = "error_message", length = 2000)
    private String errorMessage;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    protected PingLog() {
    }

    public PingLog(UUID monitorId, Integer statusCode, double responseTimeMs, boolean up, String errorMessage) {
        this.monitorId = monitorId;
        this.statusCode = statusCode;
        this.responseTimeMs = responseTimeMs;
        this.up = up;
        this.errorMessage = errorMessage == null || errorMessage.length() <= 2000
                ? errorMessage : errorMessage.substring(0, 2000);
    }

    public Long getId() { return id; }
    public UUID getMonitorId() { return monitorId; }
    public Integer getStatusCode() { return statusCode; }
    public double getResponseTimeMs() { return responseTimeMs; }
    public boolean isUp() { return up; }
    public String getErrorMessage() { return errorMessage; }
    public Instant getCreatedAt() { return createdAt; }
}
