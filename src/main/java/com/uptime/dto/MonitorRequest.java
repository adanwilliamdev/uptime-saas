package com.uptime.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Criação de monitor. Campos opcionais assumem os mesmos padrões da versão anterior. */
public record MonitorRequest(
        @NotBlank(message = "Informe o nome") @Size(max = 120, message = "Nome muito longo (máx. 120)")
        String name,

        @NotBlank(message = "Informe a URL")
        @Size(max = 500, message = "URL muito longa (máx. 500)")
        @Pattern(regexp = "^https?://\\S+$", message = "A URL deve começar com http:// ou https://")
        String url,

        @Min(value = 30, message = "Intervalo mínimo: 30s") @Max(value = 3600, message = "Intervalo máximo: 3600s")
        Integer intervalSeconds,

        @Min(value = 1, message = "Timeout mínimo: 1s") @Max(value = 60, message = "Timeout máximo: 60s")
        Integer timeoutSeconds,

        @Min(value = 100, message = "Status esperado inválido") @Max(value = 599, message = "Status esperado inválido")
        Integer expectedStatusCode,

        @JsonProperty("is_active") Boolean isActive,

        @Min(value = 1, message = "Falhas até offline: mínimo 1") @Max(value = 10, message = "Falhas até offline: máximo 10")
        Integer failureThreshold,

        @Size(max = 500, message = "Webhook muito longo")
        @Pattern(regexp = "^(https?://\\S+)?$", message = "O webhook deve começar com http:// ou https://")
        String notifyWebhookUrl,

        @Email(message = "E-mail de alerta inválido") @Size(max = 255, message = "E-mail muito longo")
        String notifyEmail,

        @Pattern(regexp = "^(?i)(GET|HEAD)?$", message = "Método HTTP deve ser GET ou HEAD")
        String httpMethod,

        @Size(max = 200, message = "Palavra-chave muito longa (máx. 200)")
        String expectedKeyword) {

    /** Compatibilidade: sem método HTTP nem palavra-chave (GET, sem verificação de corpo). */
    public MonitorRequest(String name, String url, Integer intervalSeconds, Integer timeoutSeconds, Integer expectedStatusCode, Boolean isActive, Integer failureThreshold, String notifyWebhookUrl, String notifyEmail) {
        this(name, url, intervalSeconds, timeoutSeconds, expectedStatusCode, isActive, failureThreshold, notifyWebhookUrl, notifyEmail, null, null);
    }
}
