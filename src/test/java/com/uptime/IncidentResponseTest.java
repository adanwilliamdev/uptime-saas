package com.uptime;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.uptime.domain.Incident;
import com.uptime.dto.IncidentResponse;

/** Duração de incidentes na API (unitário, sem banco). */
class IncidentResponseTest {

    @Test
    void incidenteResolvidoTemDuracaoFixa() {
        Incident i = new Incident(UUID.randomUUID(), "timeout");
        i.resolve(i.getStartedAt().plusSeconds(90));

        IncidentResponse r = IncidentResponse.from(i);

        assertThat(r.ongoing()).isFalse();
        assertThat(r.durationSeconds()).isEqualTo(90);
    }

    @Test
    void incidenteEmAndamentoContaAteAgora() {
        Incident i = new Incident(UUID.randomUUID(), "HTTP 500");

        IncidentResponse r = IncidentResponse.from(i);

        assertThat(r.ongoing()).isTrue();
        assertThat(r.resolvedAt()).isNull();
        assertThat(r.durationSeconds()).isBetween(0L, 5L);
        assertThat(r.startedAt()).isBeforeOrEqualTo(Instant.now());
    }
}
