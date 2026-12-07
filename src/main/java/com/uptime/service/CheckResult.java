package com.uptime.service;

/** Resultado bruto de uma checagem HTTP. */
public record CheckResult(Integer statusCode, double latencyMs, boolean up, String errorMessage) {
}
