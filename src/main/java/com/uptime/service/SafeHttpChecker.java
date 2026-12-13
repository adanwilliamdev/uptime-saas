package com.uptime.service;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.util.concurrent.TimeUnit;

import org.springframework.stereotype.Component;

import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Checagem HTTP com proteção SSRF. Os redirects são seguidos manualmente para que cada destino
 * seja validado pelo {@link UrlGuard}, e a conexão usa o resolvedor de {@link SafeHttp}, que
 * valida os IPs no momento do connect (sem janela de DNS rebinding).
 *
 * <p>O timeout configurado vale para a checagem inteira, somando todos os saltos. Se o status da
 * resposta já for o esperado (inclusive um 3xx), a checagem termina sem seguir o redirect.
 */
@Component
public class SafeHttpChecker implements HttpChecker {

    private static final int MAX_REDIRECTS = 5;

    private final UrlGuard guard;
    private final OkHttpClient client;

    public SafeHttpChecker(UrlGuard guard) {
        this.guard = guard;
        this.client = SafeHttp.client(guard);
    }

    @Override
    public CheckResult check(String url, int timeoutSeconds, int expectedStatusCode) {
        long start = System.nanoTime();
        long deadline = start + timeoutSeconds * 1_000_000_000L;
        try {
            URI uri = URI.create(url);
            for (int hop = 0; ; hop++) {
                guard.checkResolved(uri);
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0) {
                    throw new SocketTimeoutException("request timed out");
                }
                Request request = new Request.Builder()
                        .url(uri.toString())
                        .header("User-Agent", "Uptime-SaaS/2.0")
                        .get()
                        .build();
                Call call = client.newCall(request);
                call.timeout().timeout(remaining, TimeUnit.NANOSECONDS);
                try (Response response = call.execute()) {
                    int status = response.code();
                    if (status == expectedStatusCode) {
                        return new CheckResult(status, elapsedMs(start), true, null);
                    }
                    String location = response.header("Location");
                    if (isRedirect(status) && location != null) {
                        if (hop >= MAX_REDIRECTS) {
                            return new CheckResult(status, elapsedMs(start), false,
                                    "Redirecionamentos demais (máx. " + MAX_REDIRECTS + ")");
                        }
                        uri = uri.resolve(location);
                        continue;
                    }
                    return new CheckResult(status, elapsedMs(start), false, null);
                }
            }
        } catch (UnsafeUrlException e) {
            return new CheckResult(null, elapsedMs(start), false, "Destino bloqueado: " + e.getMessage());
        } catch (IOException | IllegalArgumentException e) {
            if (SafeHttp.isBlocked(e)) {
                return new CheckResult(null, elapsedMs(start), false, "Destino bloqueado: " + e.getMessage());
            }
            if (e instanceof InterruptedIOException && Thread.currentThread().isInterrupted()) {
                return new CheckResult(null, elapsedMs(start), false, "InterruptedException: checagem interrompida");
            }
            return new CheckResult(null, elapsedMs(start), false,
                    e.getClass().getSimpleName() + ": " + String.valueOf(e.getMessage()));
        }
    }

    private static boolean isRedirect(int status) {
        return status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
    }

    private static double elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000.0;
    }
}
