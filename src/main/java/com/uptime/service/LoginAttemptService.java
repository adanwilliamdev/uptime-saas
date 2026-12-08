package com.uptime.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Limita tentativas de login (força bruta): após {@code maxFailures} falhas dentro da janela,
 * a chave (e-mail normalizado) fica bloqueada por {@code lock}. Em memória, por instância.
 *
 * <p>Trade-off: bloquear por e-mail permite que um terceiro trave temporariamente a conta
 * de outra pessoa; em troca, impede tentativas ilimitadas de adivinhar a senha.
 */
public class LoginAttemptService {

    private static final int CLEANUP_THRESHOLD = 10_000;

    private record Attempt(int failures, Instant lastFailure, Instant lockedUntil) {
    }

    private final ConcurrentHashMap<String, Attempt> attempts = new ConcurrentHashMap<>();
    private final int maxFailures;
    private final Duration lock;
    private final Clock clock;

    public LoginAttemptService(int maxFailures, Duration lock, Clock clock) {
        this.maxFailures = Math.max(1, maxFailures);
        this.lock = lock;
        this.clock = clock;
    }

    public boolean isBlocked(String key) {
        if (key == null) {
            return false;
        }
        Attempt a = attempts.get(key);
        return a != null && a.lockedUntil() != null && clock.instant().isBefore(a.lockedUntil());
    }

    public void recordFailure(String key) {
        if (key == null) {
            return;
        }
        Instant now = clock.instant();
        attempts.compute(key, (k, cur) -> {
            if (cur != null && cur.lockedUntil() != null && now.isBefore(cur.lockedUntil())) {
                return cur; // já bloqueado: não estende o bloqueio
            }
            boolean fresh = cur == null || cur.lockedUntil() != null
                    || now.isAfter(cur.lastFailure().plus(lock));
            int failures = fresh ? 1 : cur.failures() + 1;
            Instant lockedUntil = failures >= maxFailures ? now.plus(lock) : null;
            return new Attempt(failures, now, lockedUntil);
        });
        if (attempts.size() > CLEANUP_THRESHOLD) {
            attempts.entrySet().removeIf(e -> expired(e.getValue(), now));
        }
    }

    public void recordSuccess(String key) {
        if (key != null) {
            attempts.remove(key);
        }
    }

    private boolean expired(Attempt a, Instant now) {
        Instant until = a.lockedUntil() != null ? a.lockedUntil() : a.lastFailure().plus(lock);
        return now.isAfter(until);
    }
}
