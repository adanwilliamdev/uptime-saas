package com.uptime.service;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import com.uptime.config.UptimeProperties;

/** Limita tentativas de login com falha por e-mail numa janela deslizante (anti força-bruta). */
@Component
public class LoginAttemptLimiter {

    private static final int MAX_TRACKED_KEYS = 50_000;

    private final int maxFailures;
    private final long windowNanos;
    private final Map<String, Deque<Long>> failures = new ConcurrentHashMap<>();

    public LoginAttemptLimiter(UptimeProperties props) {
        this.maxFailures = props.security().maxLoginFailures();
        this.windowNanos = Duration.ofMinutes(props.security().loginFailureWindowMinutes()).toNanos();
    }

    public boolean isBlocked(String key) {
        Deque<Long> q = failures.get(key);
        if (q == null) {
            return false;
        }
        synchronized (q) {
            prune(q, System.nanoTime());
            return q.size() >= maxFailures;
        }
    }

    public void recordFailure(String key) {
        if (failures.size() >= MAX_TRACKED_KEYS) {
            long now = System.nanoTime();
            failures.entrySet().removeIf(e -> {
                synchronized (e.getValue()) {
                    prune(e.getValue(), now);
                    return e.getValue().isEmpty();
                }
            });
        }
        Deque<Long> q = failures.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (q) {
            long now = System.nanoTime();
            prune(q, now);
            q.addLast(now);
        }
    }

    public void reset(String key) {
        failures.remove(key);
    }

    private void prune(Deque<Long> q, long now) {
        while (!q.isEmpty() && now - q.peekFirst() > windowNanos) {
            q.pollFirst();
        }
    }
}
