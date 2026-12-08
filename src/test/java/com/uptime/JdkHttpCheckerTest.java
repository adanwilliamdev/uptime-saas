package com.uptime;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetSocketAddress;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;
import com.uptime.config.UptimeProperties;
import com.uptime.service.CheckResult;
import com.uptime.service.JdkHttpChecker;
import com.uptime.service.UrlGuard;

class JdkHttpCheckerTest {

    private HttpServer server;
    private String base;

    private static UrlGuard guard(boolean allowPrivate) {
        return new UrlGuard(new UptimeProperties(
                new UptimeProperties.Security("x".repeat(32), 60, allowPrivate, 5, 15), null, null,
                new UptimeProperties.Retention(90), new UptimeProperties.Limits(50)));
    }

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/ok", ex -> { ex.sendResponseHeaders(200, -1); ex.close(); });
        server.createContext("/redir", ex -> {
            ex.getResponseHeaders().add("Location", "/ok");
            ex.sendResponseHeaders(302, -1);
            ex.close();
        });
        server.createContext("/loop", ex -> {
            ex.getResponseHeaders().add("Location", "/loop");
            ex.sendResponseHeaders(302, -1);
            ex.close();
        });
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void seguePedidoRedirecionamentoEAvaliaStatusFinal() {
        CheckResult r = new JdkHttpChecker(guard(true)).check(base + "/redir", 5, 200);
        assertThat(r.up()).isTrue();
        assertThat(r.statusCode()).isEqualTo(200);
    }

    @Test
    void respeitaStatus3xxQuandoEsperado() {
        CheckResult r = new JdkHttpChecker(guard(true)).check(base + "/redir", 5, 302);
        assertThat(r.up()).isTrue();
        assertThat(r.statusCode()).isEqualTo(302);
    }

    @Test
    void limitaRedirecionamentosInfinitos() {
        CheckResult r = new JdkHttpChecker(guard(true)).check(base + "/loop", 5, 200);
        assertThat(r.up()).isFalse();
        assertThat(r.errorMessage()).contains("Redirecionamentos demais");
    }

    @Test
    void bloqueiaDestinoPrivadoQuandoProtecaoSsrfAtiva() {
        CheckResult r = new JdkHttpChecker(guard(false)).check(base + "/ok", 5, 200);
        assertThat(r.up()).isFalse();
        assertThat(r.errorMessage()).contains("rede privada");
    }
}
