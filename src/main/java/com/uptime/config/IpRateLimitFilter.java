package com.uptime.config;

import java.io.IOException;
import java.time.Clock;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Limite por IP (janela fixa de 1 minuto) para POST em /api/v1/auth/login, /register e /refresh.
 * Em memória, por instância. Atrás de proxy reverso, configure {@code server.forward-headers-strategy}
 * para que {@code getRemoteAddr()} reflita o cliente real.
 */
@Component
public class IpRateLimitFilter extends OncePerRequestFilter {

    private static final long WINDOW_MILLIS = 60_000;
    private static final int CLEANUP_THRESHOLD = 20_000;

    private record Window(long startMillis, int count) {
    }

    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    private final int maxPerMinute;
    private final Clock clock;

    // @Autowired é obrigatório: com mais de um construtor o Spring não escolhe sozinho.
    @Autowired
    public IpRateLimitFilter(UptimeProperties props) {
        this(props.limits().authRequestsPerMinute(), Clock.systemUTC());
    }

    private IpRateLimitFilter(int maxPerMinute, Clock clock) {
        this.maxPerMinute = maxPerMinute;
        this.clock = clock;
    }

    /** Fábrica para testes (relógio injetável). */
    public static IpRateLimitFilter forTest(int maxPerMinute, Clock clock) {
        return new IpRateLimitFilter(maxPerMinute, clock);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (maxPerMinute <= 0 || !"POST".equals(request.getMethod())) {
            return true;
        }
        String path = request.getRequestURI();
        return !(path.equals("/api/v1/auth/login") || path.equals("/api/v1/auth/register")
                || path.equals("/api/v1/auth/refresh"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!tryAcquire(request.getRemoteAddr())) {
            response.setStatus(429);
            response.setHeader("Retry-After", "60");
            response.setContentType("application/json");
            response.getWriter().write("{\"detail\":\"Muitas requisições. Tente novamente em instantes.\"}");
            return;
        }
        chain.doFilter(request, response);
    }

    /** Visível para testes: consome uma permissão do IP; false se o limite da janela foi excedido. */
    public boolean tryAcquire(String ip) {
        long now = clock.millis();
        if (windows.size() > CLEANUP_THRESHOLD) {
            windows.entrySet().removeIf(e -> now - e.getValue().startMillis() >= WINDOW_MILLIS);
        }
        Window w = windows.merge(ip, new Window(now, 1), (cur, fresh) ->
                now - cur.startMillis() >= WINDOW_MILLIS ? fresh : new Window(cur.startMillis(), cur.count() + 1));
        return w.count() <= maxPerMinute;
    }
}
