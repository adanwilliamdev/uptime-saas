package com.uptime.ui;

import java.util.List;
import java.util.Locale;

/** Gráficos SVG gerados em Java (sem bibliotecas JavaScript). Cores usam variáveis do tema Lumo. */
public final class SvgCharts {

    public static final String UP = "var(--lumo-success-color)";
    public static final String DOWN = "var(--lumo-error-color)";
    public static final String WARN = "var(--lumo-warning-color)";
    public static final String PRIMARY = "var(--lumo-primary-color)";

    private SvgCharts() {
    }

    /** Mini gráfico de linha (latência) para a linha do monitor. */
    public static String sparkline(List<Double> values, String stroke) {
        int w = 112;
        int h = 36;
        String open = "<svg viewBox='0 0 " + w + " " + h + "' width='" + w + "' height='" + h
                + "' preserveAspectRatio='none' aria-hidden='true' style='display:block'>";
        if (values.size() < 2) {
            return open + "<line x1='0' y1='" + (h / 2) + "' x2='" + w + "' y2='" + (h / 2)
                    + "' stroke='var(--lumo-contrast-20pct)' stroke-width='1'/></svg>";
        }
        double min = values.stream().mapToDouble(Double::doubleValue).min().orElse(0);
        double max = values.stream().mapToDouble(Double::doubleValue).max().orElse(1);
        if (max - min < 1) {
            max = min + 1;
        }
        StringBuilder points = new StringBuilder();
        int n = values.size();
        for (int i = 0; i < n; i++) {
            double x = i * (double) w / (n - 1);
            double y = (h - 3) - (values.get(i) - min) / (max - min) * (h - 6);
            points.append(String.format(Locale.ROOT, "%.1f,%.1f ", x, y));
        }
        return open + "<polyline fill='none' stroke='" + stroke
                + "' stroke-width='1.5' stroke-linejoin='round' stroke-linecap='round' points='"
                + points.toString().trim() + "'/></svg>";
    }

    /**
     * Gráfico de barras responsivo (largura 100%).
     *
     * @param values valores de cada barra
     * @param max    valor que corresponde à altura total
     * @param colors cor de cada barra
     * @param tips   texto de tooltip de cada barra
     */
    public static String bars(List<Double> values, double max, List<String> colors, List<String> tips) {
        int w = 400;
        int h = 110;
        int n = values.size();
        StringBuilder sb = new StringBuilder("<svg viewBox='0 0 " + w + " " + h
                + "' preserveAspectRatio='none' role='img' style='width:100%;height:" + h + "px;display:block'>");
        sb.append("<line x1='0' y1='").append(h - 0.5).append("' x2='").append(w).append("' y2='").append(h - 0.5)
                .append("' stroke='var(--lumo-contrast-20pct)' stroke-width='1'/>");
        if (n > 0 && max > 0) {
            double gap = n > 1 ? 2 : 0;
            double bw = Math.max(1, (w - gap * (n - 1)) / n);
            for (int i = 0; i < n; i++) {
                double bh = Math.max(2, values.get(i) / max * (h - 4));
                double x = i * (bw + gap);
                sb.append(String.format(Locale.ROOT,
                        "<rect x='%.2f' y='%.2f' width='%.2f' height='%.2f' rx='1.5' fill='%s'><title>%s</title></rect>",
                        x, h - bh, bw, bh, colors.get(i), escape(tips.get(i))));
            }
        }
        return sb.append("</svg>").toString();
    }

    /** Ícone de pulso (marca do produto). */
    public static String pulseMark(int size) {
        return "<svg viewBox='0 0 32 32' width='" + size + "' height='" + size + "' fill='none' aria-hidden='true'>"
                + "<circle cx='16' cy='16' r='15' stroke='var(--lumo-contrast-20pct)' stroke-width='1'/>"
                + "<path d='M4 18c2.2 0 2.2-6 4.4-6s2.2 6 4.4 6 2.2-6 4.4-6 2.2 6 4.4 6 2.2-6 4.4-6' "
                + "stroke='var(--lumo-primary-color)' stroke-width='2' stroke-linecap='round' "
                + "stroke-linejoin='round' fill='none'/></svg>";
    }

    /** Onda decorativa do painel de resumo. */
    public static String wave(String stroke) {
        String d = "M-20 45 C 60 20, 100 20, 180 45 S 300 70, 380 45 S 500 20, 580 45 S 700 70, 780 45 S 860 20, 900 45";
        return "<svg viewBox='0 0 800 90' preserveAspectRatio='none' aria-hidden='true' "
                + "style='position:absolute;inset:0;width:100%;height:100%;pointer-events:none'>"
                + "<path d='" + d + "' fill='none' stroke='" + stroke + "' stroke-opacity='0.35' stroke-width='2'/></svg>";
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("'", "&#39;");
    }
}
