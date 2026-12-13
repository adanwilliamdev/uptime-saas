package com.uptime.service;

import java.io.IOException;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.util.Timeout;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.uptime.config.UptimeProperties;

/**
 * Notificações de incidentes (abertura e resolução): webhook (formato nativo para Slack, Discord e
 * Telegram; JSON genérico nos demais) e e-mail (SMTP).
 * Falhas nunca derrubam a checagem: são logadas, contabilizadas em métricas e sinalizadas pelo
 * retorno de {@link #notify}, para que o {@link IncidentNotifier} faça novas tentativas.
 * O webhook usa o mesmo cliente anti-SSRF das checagens (IP validado na conexão).
 */
@Service
public class NotificationService implements DisposableBean {

    public enum EventKind { OPENED, RESOLVED }

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final UptimeProperties props;
    private final UptimeMetrics metrics;
    private final ObjectMapper mapper;
    private final ObjectProvider<JavaMailSender> mailSender;
    private final UrlGuard guard;
    private final CloseableHttpClient client;

    public NotificationService(UptimeProperties props, UptimeMetrics metrics, ObjectMapper mapper,
                               ObjectProvider<JavaMailSender> mailSender, UrlGuard guard) {
        this.props = props;
        this.metrics = metrics;
        this.mapper = mapper;
        this.mailSender = mailSender;
        this.guard = guard;
        this.client = SafeHttpClients.create(guard);
    }

    /**
     * Envia pelos canais configurados.
     *
     * @return {@code true} se todos os canais tentados tiveram sucesso (ou se não há canal a notificar);
     *         {@code false} se algum falhou e vale tentar de novo
     */
    public boolean notify(EventKind event, String monitorName, String monitorUrl,
                          String webhookUrl, String email, String cause) {
        boolean ok = true;
        if (webhookUrl != null && !webhookUrl.isBlank()) {
            ok &= sendWebhook(webhookUrl, monitorName, monitorUrl, event, cause);
        }
        if (email != null && !email.isBlank()) {
            ok &= sendEmail(email, monitorName, monitorUrl, event, cause);
        }
        return ok;
    }

    /** Corpo do webhook no formato esperado pelo serviço de destino (decidido pelo host). */
    public static Map<String, Object> buildPayload(URI webhook, EventKind event, String name, String message) {
        String host = webhook.getHost() == null ? "" : webhook.getHost().toLowerCase(Locale.ROOT);
        String path = webhook.getPath() == null ? "" : webhook.getPath();
        Map<String, Object> body = new LinkedHashMap<>();
        if (host.equals("slack.com") || host.endsWith(".slack.com")) {
            body.put("text", message);
        } else if ((host.equals("discord.com") || host.endsWith(".discord.com")
                || host.equals("discordapp.com") || host.endsWith(".discordapp.com"))
                && path.startsWith("/api/webhooks")) {
            body.put("content", message);
        } else if (host.equals("api.telegram.org")) {
            body.put("text", message); // chat_id vai na query string da URL cadastrada
        } else {
            body.put("text", message);
            body.put("content", message);
            body.put("event", event.name().toLowerCase(Locale.ROOT));
            body.put("monitor", name);
        }
        return body;
    }

    static String buildMessage(String name, String url, EventKind event, String cause) {
        if (event == EventKind.OPENED) {
            return "🚨 Incidente aberto para \"" + name + "\" (" + url + ")\n"
                    + "Motivo: " + (cause == null || cause.isBlank() ? "indisponível" : cause);
        }
        return "✅ \"" + name + "\" (" + url + ") voltou a ficar disponível.";
    }

    private boolean sendWebhook(String webhookUrl, String name, String url, EventKind event, String cause) {
        String message = buildMessage(name, url, event, cause);
        try {
            URI uri = URI.create(webhookUrl);
            guard.checkSyntax(webhookUrl); // a validação do IP acontece na conexão (resolvedor do cliente)
            String json = mapper.writeValueAsString(buildPayload(uri, event, name, message));
            long timeoutMs = props.notifications().httpTimeoutSeconds() * 1000L;
            HttpUriRequestBase request = new HttpUriRequestBase("POST", uri);
            request.setEntity(new StringEntity(json, ContentType.APPLICATION_JSON));
            request.setConfig(RequestConfig.custom()
                    .setConnectionRequestTimeout(Timeout.of(timeoutMs, TimeUnit.MILLISECONDS))
                    .setResponseTimeout(Timeout.of(timeoutMs, TimeUnit.MILLISECONDS))
                    .build());
            try (ClassicHttpResponse response = client.executeOpen(null, request, null)) {
                if (response.getCode() >= 400) {
                    throw new IllegalStateException("HTTP " + response.getCode());
                }
            }
            metrics.notification("webhook", true);
            return true;
        } catch (Exception e) {
            metrics.notification("webhook", false);
            log.warn("Falha ao enviar webhook de incidente ({}): {}", name, e.toString());
            return false;
        }
    }

    private boolean sendEmail(String to, String name, String url, EventKind event, String cause) {
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null) {
            log.info("SMTP não configurado; notificação por e-mail ignorada ({}).", name);
            return true; // nada a reenviar: tentar de novo não adiantaria
        }
        try {
            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setFrom(props.notifications().mailFrom());
            msg.setTo(to);
            msg.setSubject("[Uptime] " + (event == EventKind.OPENED ? "Incidente" : "Resolvido") + ": " + name);
            msg.setText(buildMessage(name, url, event, cause));
            sender.send(msg);
            metrics.notification("email", true);
            return true;
        } catch (Exception e) {
            metrics.notification("email", false);
            log.warn("Falha ao enviar e-mail de incidente ({}): {}", name, e.toString());
            return false;
        }
    }

    @Override
    public void destroy() throws IOException {
        client.close();
    }
}
