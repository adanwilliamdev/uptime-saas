package com.uptime.dto;

import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Configuração da página de status pública do usuário. {@code monitorIds} é a lista completa de
 * monitores exibidos (substitui a anterior); os demais ficam privados.
 */
public record StatusPageRequest(
        @NotBlank(message = "Informe o endereço da página")
        @Pattern(regexp = "^[A-Za-z0-9][A-Za-z0-9-]{1,62}[A-Za-z0-9]$",
                message = "Endereço: 3 a 64 caracteres, só letras, números e hífen (sem hífen nas pontas)")
        String slug,

        @Size(max = 120, message = "Título muito longo (máx. 120)")
        String title,

        @NotNull(message = "Informe os monitores exibidos")
        @Size(max = 200, message = "Monitores demais (máx. 200)")
        List<UUID> monitorIds) {
}
