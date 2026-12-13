package com.uptime.service;

import java.util.UUID;

/** O que aconteceu ao registrar uma checagem: nada, incidente aberto ou resolvido. */
public record CheckOutcome(
        Kind kind,
        UUID incidentId,
        UUID monitorId,
        UUID userId,
        String monitorName,
        String monitorUrl,
        String webhookUrl,
        String email,
        String cause) {

    public enum Kind { NONE, OPENED, RESOLVED }

    public static CheckOutcome none() {
        return new CheckOutcome(Kind.NONE, null, null, null, null, null, null, null, null);
    }
}
