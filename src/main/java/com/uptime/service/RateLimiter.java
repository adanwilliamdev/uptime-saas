package com.uptime.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Limitador de janela fixa, em memória (por instância). {@code max <= 0} desativa o limite.
 * Memória limitada: janelas expiradas são varridas quando o mapa passa de {@value #CLEANUP_THRESHOLD} chaves.
 */
public class RateLimiter {

    static final int CLEANUP_THRESHOLD = 10_000;

    private record Window(Instant start, int count) {
    }

    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    private final int max;
    private final Duration window;
    private final Clock clock;

    public RateLimiter(int max, Duration window, Clock clock) {
        this.max = max;
        this.window = window;
        this.clock = clock;
    }

    /** Consome uma unidade da cota; devolve false se a cota da janela já se esgotou. */
    public boolean tryAcquire(String key) {
        if (max <= 0) {
            return true;
        }
        Instant now = clock.instant();
        boolean[] allowed = {false};
        windows.compute(key, (k, cur) -> {
            Window w = cur == null || expired(cur, now) ? new Window(now, 0) : cur;
            if (w.count() >= max) {
                return w;
            }
            allowed[0] = true;
            return new Window(w.start(), w.count() + 1);
        });
        cleanup(now);
        return allowed[0];
    }

    /** True se a cota da janela atual já foi atingida (não consome nada). */
    public boolean isLimited(String key) {
        if (max <= 0) {
            return false;
        }
        Window w = windows.get(key);
        return w != null && !expired(w, clock.instant()) && w.count() >= max;
    }

    /** Registra uma ocorrência (ex.: uma falha de login) sem verificar a cota. */
    public void hit(String key) {
        if (max <= 0) {
            return;
        }
        Instant now = clock.instant();
        windows.compute(key, (k, cur) -> cur == null || expired(cur, now)
                ? new Window(now, 1)
                : new Window(cur.start(), cur.count() + 1));
        cleanup(now);
    }

    private boolean expired(Window w, Instant now) {
        return !now.isBefore(w.start().plus(window));
    }

    private void cleanup(Instant now) {
        if (windows.size() > CLEANUP_THRESHOLD) {
            windows.entrySet().removeIf(e -> expired(e.getValue(), now));
        }
    }
}
