package com.uptime;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import org.awaitility.Awaitility;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.uptime.service.MonitorEvents;

/** Eventos de outra instância chegam aos assinantes locais via PostgreSQL LISTEN/NOTIFY. */
class EventRelayTest extends IntegrationTestBase {

    @Autowired MonitorEvents events;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper mapper;

    @Test
    void eventoDeOutraInstanciaEntregueAosAssinantesLocais() throws Exception {
        UUID monitorId = UUID.randomUUID();
        List<MonitorEvents.Event> received = new CopyOnWriteArrayList<>();
        Runnable unsubscribe = events.subscribe(received::add);
        try {
            String payload = mapper.writeValueAsString(java.util.Map.of(
                    "origin", "outra-instancia",
                    "event", new MonitorEvents.Event(MonitorEvents.Type.INCIDENT_OPENED, UUID.randomUUID(),
                            monitorId, "remoto", "HTTP 500")));

            // o LISTEN é estabelecido de forma assíncrona: reenvia até chegar
            Awaitility.await().atMost(Duration.ofSeconds(15)).pollInterval(Duration.ofMillis(500)).until(() -> {
                jdbc.queryForList("select pg_notify('uptime_events', ?)", payload);
                return received.stream().anyMatch(e -> monitorId.equals(e.monitorId()));
            });

            assertThat(received).anySatisfy(e -> {
                assertThat(e.type()).isEqualTo(MonitorEvents.Type.INCIDENT_OPENED);
                assertThat(e.monitorName()).isEqualTo("remoto");
            });
        } finally {
            unsubscribe.run();
        }
    }
}
