package com.uptime.service;

/** Executa a requisição HTTP contra o endpoint monitorado. Isolado para facilitar testes. */
public interface HttpChecker {

    CheckResult check(String url, int timeoutSeconds, int expectedStatusCode);
}
