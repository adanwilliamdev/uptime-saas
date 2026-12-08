package com.uptime.service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.uptime.config.UptimeProperties;

/**
 * Notificações de incidentes (abertura e resolução): webhook (Slack/Discord) e e-mail (SMTP).
 * Falhas nunca derrubam a checagem: são logadas e contabilizadas em métricas.
 */
@Service
public class NotificationService {

    public enum EventKind { OPENED, RESOLVED }

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final UptimeProperties props;
    private final UptimeMetrics metrics;
    private final ObjectMapper mapper;
    private final ObjectProvider<JavaMailSender> mailSender;
    private final UrlGuard guard;
    private final HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public NotificationService(UptimeProperties props, UptimeMetrics metrics, ObjectMapper mapper,
                               ObjectProvider<JavaMailSender> mailSender, UrlGuard guard) {
        this.guard = guard;
        this.props = props;
        this.metrics = metrics;
        this.mapper = mapper;
        this.mailSender = mailSender;
    }

    public void notify(EventKind event, String monitorName, String monitorUrl,
                       String webhookUrl, String email, String cause) {
        if (webhookUrl != null && !webhookUrl.isBlank()) {
            sendWebhook(webhookUrl, monitorName, monitorUrl, event, cause);
        }
        if (email != null && !email.isBlank()) {
            sendEmail(email, monitorName, monitorUrl, event, cause);
        }
    }

    static String buildMessage(String name, String url, EventKind event, String cause) {
        if (event == EventKind.OPENED) {
            return "🚨 Incidente aberto para \"" + name + "\" (" + url + ")\n"
                    + "Motivo: " + (cause == null || cause.isBlank() ? "indisponível" : cause);
        }
        return "✅ \"" + name + "\" (" + url + ") voltou a ficar disponível.";
    }

    private void sendWebhook(String webhookUrl, String name, String url, EventKind event, String cause) {
        String message = buildMessage(name, url, event, cause);
        try {
            String json = mapper.writeValueAsString(Map.of(
                    "text", message, "content", message,
                    "event", event.name().toLowerCase(), "monitor", name));
            URI target = URI.create(webhookUrl);
            guard.assertAllowed(target);
            HttpRequest request = HttpRequest.newBuilder(target)
                    .timeout(Duration.ofSeconds(props.notifications().httpTimeoutSeconds()))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();
            HttpResponse<Void> response = client.send(request, HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() >= 400) {
                throw new IllegalStateException("HTTP " + response.statusCode());
            }
            metrics.notification("webhook", true);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            metrics.notification("webhook", false);
        } catch (Exception e) {
            metrics.notification("webhook", false);
            log.warn("Falha ao enviar webhook de incidente ({}): {}", name, e.toString());
        }
    }

    private void sendEmail(String to, String name, String url, EventKind event, String cause) {
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null) {
            log.info("SMTP não configurado; notificação por e-mail ignorada ({}).", name);
            return;
        }
        try {
            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setFrom(props.notifications().mailFrom());
            msg.setTo(to);
            msg.setSubject("[Uptime] " + (event == EventKind.OPENED ? "Incidente" : "Resolvido") + ": " + name);
            msg.setText(buildMessage(name, url, event, cause));
            sender.send(msg);
            metrics.notification("email", true);
        } catch (Exception e) {
            metrics.notification("email", false);
            log.warn("Falha ao enviar e-mail de incidente ({}): {}", name, e.toString());
        }
    }
}
