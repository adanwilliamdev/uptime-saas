package com.uptime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.uptime.service.SafeHttp;
import com.uptime.service.UrlGuard;

import okhttp3.OkHttpClient;
import okhttp3.Request;

class SafeHttpTest {

    /**
     * Mesmo sem a pré-verificação do UrlGuard, o próprio cliente recusa o destino na hora de
     * resolver o nome: é isso que fecha a janela de DNS rebinding.
     */
    @Test
    void clienteBloqueiaNomeQueResolveParaIpInternoNoMomentoDaConexao() {
        OkHttpClient client = SafeHttp.client(new UrlGuard(false));
        Request request = new Request.Builder().url("http://localhost:9/").build();
        assertThatThrownBy(() -> client.newCall(request).execute()).matches(SafeHttp::isBlocked);
    }

    @Test
    void erroDeConexaoComumNaoEhTratadoComoBloqueio() {
        assertThat(SafeHttp.isBlocked(new java.io.IOException("connection refused"))).isFalse();
    }
}
