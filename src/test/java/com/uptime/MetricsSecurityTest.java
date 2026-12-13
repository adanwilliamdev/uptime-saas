package com.uptime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

class MetricsSecurityTest extends IntegrationTestBase {

    @Autowired
    MockMvc mvc;

    @Test
    void metricsExigeCredenciais() throws Exception {
        mvc.perform(get("/metrics")).andExpect(status().isUnauthorized());
    }

    @Test
    void metricsRecusaSenhaErradaEUsuarioErrado() throws Exception {
        mvc.perform(get("/metrics").with(httpBasic("prometheus", "senha-errada"))).andExpect(status().isUnauthorized());
        mvc.perform(get("/metrics").with(httpBasic("outro", "metrics-test-password")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void metricsComCredenciaisCorretasPassaPelaSeguranca() throws Exception {
        // O corpo depende do exportador Prometheus (desativado em testes); aqui só importa que a
        // segurança deixou passar.
        int s = mvc.perform(get("/metrics").with(httpBasic("prometheus", "metrics-test-password")))
                .andReturn().getResponse().getStatus();
        assertThat(s).isNotIn(401, 403);
    }

    @Test
    void healthContinuaPublico() throws Exception {
        int s = mvc.perform(get("/health")).andReturn().getResponse().getStatus();
        assertThat(s).isNotIn(401, 403);
    }
}
