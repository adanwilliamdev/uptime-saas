package com.uptime.dto;

import java.util.List;
import java.util.UUID;

/** Configuração atual da página de status do usuário ({@code enabled=false}: ainda não configurada). */
public record StatusPageResponse(boolean enabled, String slug, String title, String path, List<UUID> monitorIds) {

    public static StatusPageResponse disabled() {
        return new StatusPageResponse(false, null, null, null, List.of());
    }
}
