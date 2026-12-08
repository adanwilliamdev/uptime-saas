package com.uptime.service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import org.springframework.stereotype.Component;

/**
 * Checagem HTTP via JDK. Os redirecionamentos são seguidos manualmente (até {@value #MAX_REDIRECTS})
 * para que cada destino passe pela proteção contra SSRF. Se o status esperado for um 3xx, ele é
 * respeitado e o redirecionamento não é seguido.
 */
@Component
public class JdkHttpChecker implements HttpChecker {

    private static final int MAX_REDIRECTS = 5;

    private final UrlGuard guard;
    private final HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(30))
            .build();

    public JdkHttpChecker(UrlGuard guard) {
        this.guard = guard;
    }

    @Override
    public CheckResult check(String url, int timeoutSeconds, int expectedStatusCode) {
        long start = System.nanoTime();
        try {
            URI target = URI.create(url);
            for (int hop = 0; ; hop++) {
                guard.assertAllowed(target);
                HttpRequest request = HttpRequest.newBuilder(target)
                        .timeout(Duration.ofSeconds(timeoutSeconds))
                        .header("User-Agent", "Uptime-SaaS/2.0")
                        .GET()
                        .build();
                HttpResponse<Void> response = client.send(request, HttpResponse.BodyHandlers.discarding());
                int status = response.statusCode();

                boolean redirect = status >= 300 && status < 400 && status != expectedStatusCode;
                String location = response.headers().firstValue("Location").orElse(null);
                if (!redirect || location == null) {
                    return new CheckResult(status, elapsedMs(start), status == expectedStatusCode, null);
                }
                if (hop >= MAX_REDIRECTS) {
                    return new CheckResult(status, elapsedMs(start), false,
                            "Redirecionamentos demais (máx. " + MAX_REDIRECTS + ")");
                }
                target = target.resolve(location);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new CheckResult(null, elapsedMs(start), false, "InterruptedException: checagem interrompida");
        } catch (IOException | IllegalArgumentException e) {
            return new CheckResult(null, elapsedMs(start), false,
                    e.getClass().getSimpleName() + ": " + String.valueOf(e.getMessage()));
        }
    }

    private static double elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000.0;
    }
}
