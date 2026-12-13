package com.uptime.service;

/** Parâmetros de uma checagem HTTP. {@code method} é GET ou HEAD; {@code keyword} só vale com GET. */
public record CheckSpec(String url, int timeoutSeconds, int expectedStatusCode, String method, String keyword) {

    public CheckSpec(String url, int timeoutSeconds, int expectedStatusCode) {
        this(url, timeoutSeconds, expectedStatusCode, "GET", null);
    }
}
