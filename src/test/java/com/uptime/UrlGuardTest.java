package com.uptime;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.uptime.service.BlockedHostException;
import com.uptime.service.UnsafeUrlException;
import com.uptime.service.UrlGuard;

class UrlGuardTest {

    private final UrlGuard guard = new UrlGuard(false);

    @ParameterizedTest
    @ValueSource(strings = {
            "http://localhost/x", "http://LOCALHOST./x", "http://api.localhost/",
            "http://127.0.0.1/", "http://127.1/", "http://2130706433/", "http://0x7f.0.0.1/",
            "http://10.0.0.5/", "http://192.168.1.1/", "http://172.16.0.1/",
            "http://169.254.169.254/latest/meta-data", "http://100.100.100.200/", "http://0.0.0.0/",
            "http://[::1]/", "http://[::ffff:127.0.0.1]/", "http://[fd00::1]/", "http://[fe80::1]/",
            "ftp://example.com", "file:///etc/passwd", "http://"})
    void bloqueiaDestinosInternosEEsquemasInvalidos(String url) {
        assertThatThrownBy(() -> guard.checkSyntax(url)).isInstanceOf(UnsafeUrlException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://example.com/health", "http://8.8.8.8/", "https://1.1.1.1:8443/x",
            "http://[2606:4700:4700::1111]/"})
    void permiteDestinosPublicos(String url) {
        assertThatCode(() -> guard.checkSyntax(url)).doesNotThrowAnyException();
    }

    @Test
    void verificacaoResolvidaBloqueiaIpInternoLiteral() {
        assertThatThrownBy(() -> guard.checkResolved(URI.create("http://169.254.169.254/")))
                .isInstanceOf(UnsafeUrlException.class);
        assertThatThrownBy(() -> guard.checkResolved(URI.create("http://127.0.0.1:5433/")))
                .isInstanceOf(UnsafeUrlException.class);
    }

    @Test
    void permitirAlvosPrivadosDesativaABloqueio() {
        UrlGuard open = new UrlGuard(true);
        assertThatCode(() -> open.checkSyntax("http://localhost:8080/health")).doesNotThrowAnyException();
        assertThatThrownBy(() -> open.checkSyntax("ftp://x.com")).isInstanceOf(UnsafeUrlException.class);
    }

    @Test
    void resolvePublicBloqueiaNomesQueResolvemParaIpInterno() {
        assertThatThrownBy(() -> guard.resolvePublic("localhost")).isInstanceOf(BlockedHostException.class);
        assertThatThrownBy(() -> guard.resolvePublic("127.0.0.1")).isInstanceOf(BlockedHostException.class);
        assertThatThrownBy(() -> guard.resolvePublic("169.254.169.254")).isInstanceOf(BlockedHostException.class);
    }

    @Test
    void resolvePublicPermiteIpPublicoEAlvosPrivadosQuandoLiberado() throws Exception {
        assertThatCode(() -> guard.resolvePublic("8.8.8.8")).doesNotThrowAnyException();
        assertThatCode(() -> new UrlGuard(true).resolvePublic("127.0.0.1")).doesNotThrowAnyException();
    }
}
