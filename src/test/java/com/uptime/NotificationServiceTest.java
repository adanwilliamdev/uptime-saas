package com.uptime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import com.uptime.config.UptimeProperties;
import com.uptime.service.NotificationService;
import com.uptime.service.NotificationService.EventKind;
import com.uptime.service.UptimeMetrics;
import com.uptime.service.UrlGuard;

class NotificationServiceTest {

    private HttpServer server;
    private String base;
    private final List<String> bodies = Collections.synchronizedList(new ArrayList<>());
    private final AtomicInteger status = new AtomicInteger(200);

    @SuppressWarnings("unchecked")
    private NotificationService service() {
        UptimeProperties props = new UptimeProperties(null, null, new UptimeProperties.Notifications(5, "from@x.com"),
                new UptimeProperties.Limits(50, 20), new UptimeProperties.Retention(90),
                new UptimeProperties.Checks(true), new UptimeProperties.Login(5, 15));
        ObjectProvider<JavaMailSender> noMail = mock(ObjectProvider.class);
        when(noMail.getIfAvailable()).thenReturn(null);
        return new NotificationService(props, mock(UptimeMetrics.class), new ObjectMapper(), noMail, new UrlGuard(true));
    }

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/hook", ex -> {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            ex.getRequestBody().transferTo(buf);
            bodies.add(buf.toString(StandardCharsets.UTF_8));
            ex.sendResponseHeaders(status.get(), -1);
            ex.close();
        });
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void webhookGenericoRetornaTrueEEnviaEventoEMonitor() {
        boolean ok = service().notify(EventKind.OPENED, "API", "https://api.example.com",
                base + "/hook", null, "HTTP 500");

        assertThat(ok).isTrue();
        assertThat(bodies).singleElement().satisfies(b -> assertThat(b)
                .contains("\"event\":\"opened\"").contains("\"monitor\":\"API\"").contains("HTTP 500"));
    }

    @Test
    void webhookComErroHttpRetornaFalseParaPermitirRetry() {
        status.set(500);

        boolean ok = service().notify(EventKind.OPENED, "API", "https://api.example.com", base + "/hook", null, "x");

        assertThat(ok).isFalse();
    }

    @Test
    void webhookInalcancavelRetornaFalse() {
        boolean ok = service().notify(EventKind.RESOLVED, "API", "https://api.example.com",
                "http://127.0.0.1:1/hook", null, null);

        assertThat(ok).isFalse();
    }

    @Test
    void semCanaisConfiguradosConsideraEntregue() {
        assertThat(service().notify(EventKind.OPENED, "API", "https://x.com", null, null, "x")).isTrue();
    }

    @Test
    void emailConfiguradoSemSmtpNaoGeraRetryInfinito() {
        assertThat(service().notify(EventKind.OPENED, "API", "https://x.com", null, "a@b.com", "x")).isTrue();
    }

    @Test
    void payloadSlackTemSomenteText() {
        var body = NotificationService.buildPayload(URI.create("https://hooks.slack.com/services/T/B/x"),
                EventKind.OPENED, "API", "msg");
        assertThat(body).containsOnlyKeys("text");
    }

    @Test
    void payloadDiscordTemSomenteContent() {
        var body = NotificationService.buildPayload(URI.create("https://discord.com/api/webhooks/1/abc"),
                EventKind.OPENED, "API", "msg");
        assertThat(body).containsOnlyKeys("content");
    }

    @Test
    void payloadTelegramTemSomenteText() {
        var body = NotificationService.buildPayload(
                URI.create("https://api.telegram.org/bot123:ABC/sendMessage?chat_id=42"), EventKind.OPENED, "API", "msg");
        assertThat(body).containsOnlyKeys("text");
    }
}
