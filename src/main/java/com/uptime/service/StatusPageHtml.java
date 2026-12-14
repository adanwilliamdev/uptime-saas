package com.uptime.service;

import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import com.uptime.dto.PublicStatusResponse;

/**
 * Renderiza a página de status como HTML estático, sem JavaScript. Todo texto vindo do usuário
 * (títulos, nomes de monitor) é escapado.
 */
public final class StatusPageHtml {

    private static final DateTimeFormatter WHEN =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm 'UTC'", Locale.ROOT).withZone(ZoneOffset.UTC);

    private StatusPageHtml() {
    }

    public static String escape(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&#39;");
                default -> out.append(c);
            }
        }
        return out.toString();
    }

    private static String overallLabel(String overall) {
        return switch (overall) {
            case "operational" -> "Todos os sistemas operacionais";
            case "partial_outage" -> "Instabilidade parcial";
            case "major_outage" -> "Indisponibilidade geral";
            default -> "Status indisponível";
        };
    }

    private static String statusLabel(String status) {
        return switch (status) {
            case "up" -> "Operacional";
            case "down" -> "Fora do ar";
            case "paused" -> "Pausado";
            default -> "Aguardando";
        };
    }

    private static String color(String key) {
        return switch (key) {
            case "up", "operational" -> "ok";
            case "down", "major_outage" -> "bad";
            case "partial_outage" -> "warn";
            default -> "idle";
        };
    }

    static String duration(long seconds) {
        if (seconds < 60) {
            return seconds + " s";
        }
        long minutes = seconds / 60;
        if (minutes < 60) {
            return minutes + " min";
        }
        long hours = minutes / 60;
        if (hours < 48) {
            return hours + " h " + (minutes % 60) + " min";
        }
        return (hours / 24) + " d " + (hours % 24) + " h";
    }

    public static String render(PublicStatusResponse s) {
        String title = escape(s.title());
        StringBuilder h = new StringBuilder(4096);
        h.append("<!doctype html><html lang=\"pt-BR\"><head><meta charset=\"utf-8\">")
                .append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
                .append("<meta name=\"robots\" content=\"noindex\">")
                .append("<title>").append(title).append("</title><style>")
                .append(":root{--bg:#f6f7f9;--card:#fff;--fg:#1b1f24;--mut:#667085;--line:#e4e7ec;")
                .append("--ok:#12b76a;--bad:#f04438;--warn:#f79009;--idle:#98a2b3}")
                .append("@media(prefers-color-scheme:dark){:root{--bg:#0f1318;--card:#171c23;--fg:#e8ecf1;")
                .append("--mut:#98a2b3;--line:#2a313b}}")
                .append("*{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--fg);")
                .append("font:16px/1.5 system-ui,-apple-system,Segoe UI,Roboto,sans-serif}")
                .append("main{max-width:760px;margin:0 auto;padding:32px 16px 64px}")
                .append("h1{font-size:1.5rem;margin:0 0 20px}h2{font-size:1.05rem;margin:32px 0 12px}")
                .append(".card{background:var(--card);border:1px solid var(--line);border-radius:12px}")
                .append(".banner{padding:18px 20px;font-weight:600;display:flex;align-items:center;gap:12px}")
                .append(".row{display:flex;align-items:center;gap:12px;padding:14px 20px;")
                .append("border-top:1px solid var(--line);flex-wrap:wrap}.row:first-child{border-top:0}")
                .append(".name{flex:1;min-width:140px;font-weight:500}.mut{color:var(--mut);font-size:.875rem}")
                .append(".dot{width:12px;height:12px;border-radius:50%;flex:none}")
                .append(".ok{background:var(--ok)}.bad{background:var(--bad)}.warn{background:var(--warn)}")
                .append(".idle{background:var(--idle)}footer{margin-top:32px;text-align:center}")
                .append("</style></head><body><main><h1>").append(title).append("</h1>");

        String overallKey = color(s.overall());
        h.append("<div class=\"card banner\"><span class=\"dot ").append(overallKey).append("\"></span>")
                .append(overallLabel(s.overall())).append("</div>");

        h.append("<h2>Serviços</h2><div class=\"card\">");
        if (s.components().isEmpty()) {
            h.append("<div class=\"row mut\">Nenhum serviço publicado.</div>");
        }
        for (PublicStatusResponse.Component c : s.components()) {
            h.append("<div class=\"row\"><span class=\"dot ").append(color(c.status())).append("\"></span>")
                    .append("<span class=\"name\">").append(escape(c.name())).append("</span>");
            if (c.uptimePercent() != null) {
                h.append("<span class=\"mut\">")
                        .append(String.format(Locale.ROOT, "%.2f%%", c.uptimePercent()))
                        .append(" em ").append(s.uptimeWindowDays()).append(" dias</span>");
            }
            h.append("<span class=\"mut\">").append(statusLabel(c.status())).append("</span></div>");
        }
        h.append("</div>");

        h.append("<h2>Incidentes recentes</h2><div class=\"card\">");
        if (s.incidents().isEmpty()) {
            h.append("<div class=\"row mut\">Nenhum incidente recente.</div>");
        }
        for (PublicStatusResponse.Incident i : s.incidents()) {
            boolean open = i.resolvedAt() == null;
            h.append("<div class=\"row\"><span class=\"dot ").append(open ? "bad" : "ok").append("\"></span>")
                    .append("<span class=\"name\">").append(escape(i.component())).append("</span>")
                    .append("<span class=\"mut\">").append(WHEN.format(i.startedAt())).append(" · ")
                    .append(open ? "em andamento há " : "durou ").append(duration(i.durationSeconds()))
                    .append("</span></div>");
        }
        h.append("</div><footer class=\"mut\">Atualizado em ").append(WHEN.format(s.generatedAt()))
                .append("</footer></main></body></html>");
        return h.toString();
    }

    /** Página mostrada quando o endereço não existe (mesma aparência, sem revelar detalhes). */
    public static String notFound() {
        return "<!doctype html><html lang=\"pt-BR\"><head><meta charset=\"utf-8\"><meta name=\"robots\" content=\"noindex\">"
                + "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>Página não encontrada</title></head>"
                + "<body style=\"font-family:system-ui,sans-serif;text-align:center;padding:64px 16px\">"
                + "<h1>Página não encontrada</h1><p>Esta página de status não existe ou foi desativada.</p></body></html>";
    }
}
