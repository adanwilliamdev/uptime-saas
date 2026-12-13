package com.uptime;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@TestPropertySource(properties = {
        "uptime.rate-limit.register-max=2",
        "uptime.rate-limit.login-failures-max=3"})
class AuthRateLimitIntegrationTest extends IntegrationTestBase {

    @Autowired
    MockMvc mvc;

    private static String creds(String email, String password) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }

    @Test
    void cadastrosPorIpSaoLimitados() throws Exception {
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                            .content(creds("rl-" + UUID.randomUUID() + "@example.com", "supersecret123")))
                    .andExpect(status().isCreated());
        }
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(creds("rl-" + UUID.randomUUID() + "@example.com", "supersecret123")))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void falhasDeLoginPorIpBloqueiamMesmoComEmailsDiferentes() throws Exception {
        for (int i = 0; i < 3; i++) {
            mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content(creds("nao-existe-" + UUID.randomUUID() + "@example.com", "qualquer-senha-1")))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(creds("nao-existe-" + UUID.randomUUID() + "@example.com", "qualquer-senha-1")))
                .andExpect(status().isTooManyRequests());
    }
}
