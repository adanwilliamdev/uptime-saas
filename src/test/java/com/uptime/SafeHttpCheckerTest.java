package com.uptime;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetSocketAddress;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;
import com.uptime.service.CheckResult;
import com.uptime.service.CheckSpec;
import com.uptime.service.SafeHttpChecker;
import com.uptime.service.UrlGuard;

class SafeHttpCheckerTest {

    private HttpServer server;
    private String base;

    private static UrlGuard guard(boolean allowPrivate) {
        return new UrlGuard(allowPrivate);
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
        server.createContext("/page", ex -> {
            byte[] body = "<html>Tudo certo: OK_MARKER</html>".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            ex.sendResponseHeaders(200, body.length);
            ex.getResponseBody().write(body);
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
        CheckResult r = new SafeHttpChecker(guard(true)).check(new CheckSpec(base + "/redir", 5, 200));
        assertThat(r.up()).isTrue();
        assertThat(r.statusCode()).isEqualTo(200);
    }

    @Test
    void respeitaStatus3xxQuandoEsperado() {
        CheckResult r = new SafeHttpChecker(guard(true)).check(new CheckSpec(base + "/redir", 5, 302));
        assertThat(r.up()).isTrue();
        assertThat(r.statusCode()).isEqualTo(302);
    }

    @Test
    void limitaRedirecionamentosInfinitos() {
        CheckResult r = new SafeHttpChecker(guard(true)).check(new CheckSpec(base + "/loop", 5, 200));
        assertThat(r.up()).isFalse();
        assertThat(r.errorMessage()).contains("Redirecionamentos demais");
    }

    @Test
    void bloqueiaDestinoPrivadoQuandoProtecaoSsrfAtiva() {
        CheckResult r = new SafeHttpChecker(guard(false)).check(new CheckSpec(base + "/ok", 5, 200));
        assertThat(r.up()).isFalse();
        assertThat(r.errorMessage()).contains("Destino bloqueado");
    }

    @Test
    void palavraChaveEncontradaNoCorpoMarcaUp() {
        CheckResult r = new SafeHttpChecker(guard(true))
                .check(new CheckSpec(base + "/page", 5, 200, "GET", "OK_MARKER"));
        assertThat(r.up()).isTrue();
    }

    @Test
    void palavraChaveAusenteMarcaDownComMensagem() {
        CheckResult r = new SafeHttpChecker(guard(true))
                .check(new CheckSpec(base + "/page", 5, 200, "GET", "NAO_EXISTE"));
        assertThat(r.up()).isFalse();
        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(r.errorMessage()).contains("Palavra-chave").contains("NAO_EXISTE");
    }

    @Test
    void metodoHeadFunciona() {
        CheckResult r = new SafeHttpChecker(guard(true)).check(new CheckSpec(base + "/ok", 5, 200, "HEAD", null));
        assertThat(r.up()).isTrue();
    }
}
