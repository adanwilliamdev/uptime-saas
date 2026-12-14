package com.uptime.service;

import java.util.Collection;

/** Regra do estado geral da página de status (pura, sem dependências). */
public final class StatusSummary {

    private StatusSummary() {
    }

    /**
     * Considera só monitores com estado conhecido ({@code up}/{@code down}); pausados e pendentes
     * não pioram nem melhoram o resumo.
     */
    public static String overall(Collection<String> statuses) {
        long up = 0;
        long down = 0;
        for (String s : statuses) {
            if ("up".equals(s)) {
                up++;
            } else if ("down".equals(s)) {
                down++;
            }
        }
        if (up + down == 0) {
            return "unknown";
        }
        if (down == 0) {
            return "operational";
        }
        return up == 0 ? "major_outage" : "partial_outage";
    }
}
