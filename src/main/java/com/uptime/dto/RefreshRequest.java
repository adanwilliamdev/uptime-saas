package com.uptime.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RefreshRequest(
        @NotBlank(message = "Informe o refresh_token") @Size(max = 200, message = "refresh_token inválido")
        String refreshToken) {
}
