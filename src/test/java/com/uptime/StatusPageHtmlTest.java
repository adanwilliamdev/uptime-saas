package com.uptime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.uptime.dto.PublicStatusResponse;
import com.uptime.service.StatusPageHtml;
import com.uptime.service.StatusSummary;

/** Testes unitários (sem Docker) da regra de resumo e do HTML da página de status pública. */
class StatusPageHtmlTest {

    private static final Instant NOW = Instant.parse("2026-12-14T12:00:00Z");

    @Test
    void resumoGeralIgnoraPausadosEPendentes() {
        assertEquals("unknown", StatusSummary.overall(List.of()));
        assertEquals("unknown", StatusSummary.overall(List.of("paused", "pending")));
        assertEquals("operational", StatusSummary.overall(List.of("up", "up", "paused")));
        assertEquals("partial_outage", StatusSummary.overall(List.of("up", "down")));
        assertEquals("major_outage", StatusSummary.overall(List.of("down", "pending")));
    }

    @Test
    void textoDoUsuarioEhEscapado() {
        var status = new PublicStatusResponse("<b>Acme</b>", "partial_outage", NOW, 30,
                List.of(new PublicStatusResponse.Component("<script>alert(1)</script>", "down", 99.5, 120.0),
                        new PublicStatusResponse.Component("API", "up", null, null)),
                List.of(new PublicStatusResponse.Incident("\"x\" & 'y'", NOW.minusSeconds(3600), null, 3600)));

        String html = StatusPageHtml.render(status);

        assertFalse(html.contains("<script>"), "nome de monitor não pode virar HTML");
        assertFalse(html.contains("<b>Acme"), "título não pode virar HTML");
        assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"));
        assertTrue(html.contains("&quot;x&quot; &amp; &#39;y&#39;"));
        assertTrue(html.contains("99.50% em 30 dias"));
        assertTrue(html.contains("em andamento há 1 h 0 min"));
        assertTrue(html.contains("Instabilidade parcial"));
    }

    @Test
    void paginaSemServicosNemIncidentes() {
        String html = StatusPageHtml.render(new PublicStatusResponse("Status", "unknown", NOW, 30, List.of(), List.of()));
        assertTrue(html.contains("Nenhum serviço publicado"));
        assertTrue(html.contains("Nenhum incidente recente"));
    }
}
