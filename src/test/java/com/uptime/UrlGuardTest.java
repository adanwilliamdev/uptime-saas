package com.uptime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;

import org.junit.jupiter.api.Test;

import com.uptime.config.UptimeProperties;
import com.uptime.service.UrlGuard;

class UrlGuardTest {

    private static UrlGuard guard(boolean allowPrivate) {
        return new UrlGuard(new UptimeProperties(
                new UptimeProperties.Security("x".repeat(32), 60, allowPrivate, 5, 15),
                new UptimeProperties.Scheduler(false, 5),
                new UptimeProperties.Notifications(5, "a@b.c"),
                new UptimeProperties.Retention(90),
                new UptimeProperties.Limits(50)));
    }

    @Test
    void bloqueiaDestinosLocaisEPrivados() {
        UrlGuard g = guard(false);
        for (String url : new String[] {"http://localhost:8080", "http://127.0.0.1/", "http://10.0.0.5/",
                "http://192.168.1.10/", "http://169.254.169.254/latest/meta-data", "http://[::1]/",
                "http://100.64.0.1/", "http://2130706433/", "http://servico.internal/"}) {
            assertThatThrownBy(() -> g.validateConfigured(url)).as(url).isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(() -> g.assertAllowed(URI.create("http://127.0.0.1:9/")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aceitaHostPublicoEEsquemaHttp() {
        UrlGuard g = guard(false);
        g.validateConfigured("https://example.com/health");
        g.validateConfigured("http://8.8.8.8/");
        assertThatThrownBy(() -> g.validateConfigured("ftp://example.com")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void permiteDestinosPrivadosQuandoConfigurado() {
        UrlGuard g = guard(true);
        g.validateConfigured("http://localhost:8080");
        g.assertAllowed(URI.create("http://127.0.0.1:9/"));
        assertThat(true).isTrue();
    }
}
