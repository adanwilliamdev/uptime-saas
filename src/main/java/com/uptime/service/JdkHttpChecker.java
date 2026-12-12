package com.uptime.service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;

import org.springframework.stereotype.Component;

/**
 * Checagem HTTP com proteção SSRF: os redirects são seguidos manualmente para que cada
 * destino (inclusive o de cada redirecionamento) seja validado pelo {@link UrlGuard}.
 * O timeout configurado vale para a checagem inteira, somando todos os saltos.
 * Se o status esperado for um redirect (301/302/303/307/308), o redirect não é seguido e
 * o próprio status da primeira resposta é comparado.
 */
@Component
public class JdkHttpChecker implements HttpChecker {

    private static final int MAX_REDIRECTS = 5;

    private final UrlGuard guard;
    private final HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public JdkHttpChecker(UrlGuard guard) {
        this.guard = guard;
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
                    throw new HttpTimeoutException("request timed out");
                }
                HttpRequest request = HttpRequest.newBuilder(uri)
                        .timeout(Duration.ofNanos(remaining))
                        .header("User-Agent", "Uptime-SaaS/2.0")
                        .GET()
                        .build();
                HttpResponse<Void> response = client.send(request, HttpResponse.BodyHandlers.discarding());
                int status = response.statusCode();
                String location = response.headers().firstValue("Location").orElse(null);
                if (isRedirect(status) && location != null && !isRedirect(expectedStatusCode)) {
                    if (hop >= MAX_REDIRECTS) {
                        return new CheckResult(status, elapsedMs(start), false,
                                "Redirecionamentos demais (máx. " + MAX_REDIRECTS + ")");
                    }
                    uri = uri.resolve(location);
                    continue;
                }
                return new CheckResult(status, elapsedMs(start), status == expectedStatusCode, null);
            }
        } catch (UnsafeUrlException e) {
            return new CheckResult(null, elapsedMs(start), false, "Destino bloqueado: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new CheckResult(null, elapsedMs(start), false, "InterruptedException: checagem interrompida");
        } catch (IOException | IllegalArgumentException e) {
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
