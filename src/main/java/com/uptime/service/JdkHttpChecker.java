package com.uptime.service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import org.springframework.stereotype.Component;

@Component
public class JdkHttpChecker implements HttpChecker {

    private final HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.ALWAYS)
            .connectTimeout(Duration.ofSeconds(30))
            .build();

    @Override
    public CheckResult check(String url, int timeoutSeconds, int expectedStatusCode) {
        long start = System.nanoTime();
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("User-Agent", "Uptime-SaaS/2.0")
                    .GET()
                    .build();
            HttpResponse<Void> response = client.send(request, HttpResponse.BodyHandlers.discarding());
            double latency = elapsedMs(start);
            int status = response.statusCode();
            return new CheckResult(status, latency, status == expectedStatusCode, null);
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
