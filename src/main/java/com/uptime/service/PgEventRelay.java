package com.uptime.service;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import org.postgresql.PGConnection;
import org.postgresql.PGNotification;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;

/**
 * Difunde os eventos do dashboard entre instâncias via PostgreSQL {@code LISTEN/NOTIFY}.
 * Cada instância tem um id; notificações originadas nela mesma são ignoradas (já foram entregues
 * localmente por {@link MonitorEvents#publish}). Uma conexão dedicada (fora do pool) fica em
 * {@code LISTEN} e reconecta com backoff se cair. Falhas aqui nunca afetam as checagens.
 */
@Component
@ConditionalOnProperty(name = "uptime.events.pg-notify.enabled", havingValue = "true", matchIfMissing = true)
public class PgEventRelay {

    static final String CHANNEL = "uptime_events";
    private static final int MAX_CAUSE = 500; // NOTIFY aceita no máximo ~8000 bytes de payload

    private static final Logger log = LoggerFactory.getLogger(PgEventRelay.class);

    record Envelope(String origin, MonitorEvents.Event event) {
    }

    private final String instanceId = UUID.randomUUID().toString();
    private final MonitorEvents events;
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final Environment env;
    private volatile boolean running;
    private volatile Thread thread;

    public PgEventRelay(MonitorEvents events, JdbcTemplate jdbc, ObjectMapper mapper, Environment env) {
        this.events = events;
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.env = env;
    }

    @PostConstruct
    void start() {
        String url = env.getProperty("spring.datasource.url", "");
        if (!url.startsWith("jdbc:postgresql")) {
            log.info("LISTEN/NOTIFY desativado: o banco não é PostgreSQL.");
            return;
        }
        events.setRemoteBroadcaster(this::broadcast);
        running = true;
        thread = new Thread(this::listenLoop, "pg-event-listener");
        thread.setDaemon(true);
        thread.start();
    }

    @PreDestroy
    void stop() {
        running = false;
        Thread t = thread;
        if (t != null) {
            t.interrupt();
        }
    }

    void broadcast(MonitorEvents.Event event) {
        try {
            MonitorEvents.Event slim = new MonitorEvents.Event(event.type(), event.userId(), event.monitorId(),
                    event.monitorName(), truncate(event.cause()));
            String payload = mapper.writeValueAsString(new Envelope(instanceId, slim));
            jdbc.queryForList("select pg_notify(?, ?)", CHANNEL, payload);
        } catch (Exception e) {
            log.warn("Falha ao difundir evento para outras instâncias: {}", e.toString());
        }
    }

    private void listenLoop() {
        long backoffMs = 1_000;
        while (running) {
            try (Connection conn = DriverManager.getConnection(env.getProperty("spring.datasource.url"),
                    env.getProperty("spring.datasource.username"), env.getProperty("spring.datasource.password"))) {
                try (Statement st = conn.createStatement()) {
                    st.execute("LISTEN " + CHANNEL);
                }
                PGConnection pg = conn.unwrap(PGConnection.class);
                backoffMs = 1_000;
                while (running) {
                    PGNotification[] notifications = pg.getNotifications(5_000);
                    if (notifications == null) {
                        continue;
                    }
                    for (PGNotification n : notifications) {
                        handle(n.getParameter());
                    }
                }
            } catch (SQLException e) {
                if (running) {
                    log.warn("Conexão LISTEN perdida ({}); nova tentativa em {} ms", e.getMessage(), backoffMs);
                    sleep(backoffMs);
                    backoffMs = Math.min(backoffMs * 2, 30_000);
                }
            }
        }
    }

    private void handle(String payload) {
        try {
            Envelope envelope = mapper.readValue(payload, Envelope.class);
            if (!instanceId.equals(envelope.origin())) {
                events.receiveRemote(envelope.event());
            }
        } catch (Exception e) {
            log.warn("Evento recebido via NOTIFY ignorado: {}", e.toString());
        }
    }

    private static String truncate(String s) {
        return s == null || s.length() <= MAX_CAUSE ? s : s.substring(0, MAX_CAUSE);
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
