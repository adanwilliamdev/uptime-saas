package com.uptime.domain;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.DynamicUpdate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@DynamicUpdate
@Table(name = "monitors")
public class Monitor {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, length = 500)
    private String url;

    @Column(name = "interval_seconds", nullable = false)
    private int intervalSeconds = 60;

    @Column(name = "timeout_seconds", nullable = false)
    private int timeoutSeconds = 5;

    @Column(name = "expected_status_code", nullable = false)
    private int expectedStatusCode = 200;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    /** Falhas consecutivas necessárias para declarar o monitor offline (anti-flapping). */
    @Column(name = "failure_threshold", nullable = false)
    private int failureThreshold = 2;

    @Column(name = "consecutive_failures", nullable = false)
    private int consecutiveFailures = 0;

    @Column(name = "consecutive_successes", nullable = false)
    private int consecutiveSuccesses = 0;

    /** Estado consolidado a partir das checagens (null = ainda não checado). */
    @Column(name = "last_status")
    private Boolean lastStatus;

    @Column(name = "last_checked_at")
    private Instant lastCheckedAt;

    @Column(name = "notify_webhook_url", length = 500)
    private String notifyWebhookUrl;

    @Column(name = "notify_email", length = 255)
    private String notifyEmail;

    /** Próxima checagem devida (null = imediatamente). Avançado ao "reivindicar" o monitor no agendador. */
    @Column(name = "next_check_at")
    private Instant nextCheckAt;

    @Column(name = "http_method", nullable = false, length = 10)
    private String httpMethod = "GET";

    /** Se preenchida, a resposta (GET) precisa conter este texto para o monitor ser considerado "up". */
    @Column(name = "expected_keyword", length = 200)
    private String expectedKeyword;

    /** Exibido na página de status pública do dono? Só vale se o usuário ativou a página. */
    @Column(name = "is_public", nullable = false)
    private boolean publicVisible = false;

    protected Monitor() {
    }

    public Monitor(UUID userId, String name, String url) {
        this.userId = userId;
        this.name = name;
        this.url = url;
    }

    /** Estado amigável: paused, pending, up ou down. */
    public String status() {
        if (!active) {
            return "paused";
        }
        if (lastStatus == null) {
            return "pending";
        }
        return lastStatus ? "up" : "down";
    }

    public UUID getId() { return id; }
    public UUID getUserId() { return userId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }
    public int getIntervalSeconds() { return intervalSeconds; }
    public void setIntervalSeconds(int v) { this.intervalSeconds = v; }
    public int getTimeoutSeconds() { return timeoutSeconds; }
    public void setTimeoutSeconds(int v) { this.timeoutSeconds = v; }
    public int getExpectedStatusCode() { return expectedStatusCode; }
    public void setExpectedStatusCode(int v) { this.expectedStatusCode = v; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public Instant getCreatedAt() { return createdAt; }
    public int getFailureThreshold() { return failureThreshold; }
    public void setFailureThreshold(int v) { this.failureThreshold = v; }
    public int getConsecutiveFailures() { return consecutiveFailures; }
    public void setConsecutiveFailures(int v) { this.consecutiveFailures = v; }
    public int getConsecutiveSuccesses() { return consecutiveSuccesses; }
    public void setConsecutiveSuccesses(int v) { this.consecutiveSuccesses = v; }
    public Boolean getLastStatus() { return lastStatus; }
    public void setLastStatus(Boolean lastStatus) { this.lastStatus = lastStatus; }
    public Instant getLastCheckedAt() { return lastCheckedAt; }
    public void setLastCheckedAt(Instant lastCheckedAt) { this.lastCheckedAt = lastCheckedAt; }
    public String getNotifyWebhookUrl() { return notifyWebhookUrl; }
    public void setNotifyWebhookUrl(String v) { this.notifyWebhookUrl = v; }
    public Instant getNextCheckAt() { return nextCheckAt; }
    public void setNextCheckAt(Instant nextCheckAt) { this.nextCheckAt = nextCheckAt; }
    public String getHttpMethod() { return httpMethod; }
    public void setHttpMethod(String httpMethod) { this.httpMethod = httpMethod; }
    public String getExpectedKeyword() { return expectedKeyword; }
    public void setExpectedKeyword(String expectedKeyword) { this.expectedKeyword = expectedKeyword; }
    public String getNotifyEmail() { return notifyEmail; }
    public void setNotifyEmail(String v) { this.notifyEmail = v; }
    public boolean isPublicVisible() { return publicVisible; }
    public void setPublicVisible(boolean publicVisible) { this.publicVisible = publicVisible; }
}
