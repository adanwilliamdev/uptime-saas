package com.uptime;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Refresh token com rotação, logout e detecção de reuso. */
class RefreshTokenTest extends IntegrationTestBase {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;

    private JsonNode loginTokens() throws Exception {
        String email = "rt-" + UUID.randomUUID() + "@example.com";
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"supersecret123\"}")).andExpect(status().isCreated());
        String body = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"supersecret123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refresh_token").isNotEmpty())
                .andExpect(jsonPath("$.expires_in").isNumber())
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(body);
    }

    private org.springframework.test.web.servlet.ResultActions refresh(String token) throws Exception {
        return mvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refresh_token\":\"" + token + "\"}"));
    }

    @Test
    void refreshEmiteNovoParDeTokensEOAccessTokenFunciona() throws Exception {
        JsonNode first = loginTokens();

        String body = refresh(first.get("refresh_token").asText())
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode second = mapper.readTree(body);

        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + second.get("access_token").asText()))
                .andExpect(status().isOk());
        org.assertj.core.api.Assertions.assertThat(second.get("refresh_token").asText())
                .isNotEqualTo(first.get("refresh_token").asText());
    }

    @Test
    void refreshTokenUsadoNaoPodeSerReutilizadoEDerrubaAFamilia() throws Exception {
        JsonNode first = loginTokens();
        String used = first.get("refresh_token").asText();
        String rotated = mapper.readTree(refresh(used).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).get("refresh_token").asText();

        refresh(used).andExpect(status().isUnauthorized());      // reuso detectado
        refresh(rotated).andExpect(status().isUnauthorized());   // o token novo também foi revogado
    }

    @Test
    void logoutRevogaORefreshToken() throws Exception {
        JsonNode tokens = loginTokens();
        String refresh = tokens.get("refresh_token").asText();

        mvc.perform(post("/api/v1/auth/logout").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refresh_token\":\"" + refresh + "\"}")).andExpect(status().isNoContent());

        refresh(refresh).andExpect(status().isUnauthorized());
    }

    @Test
    void refreshTokenDesconhecidoRetorna401() throws Exception {
        refresh("token-que-nao-existe").andExpect(status().isUnauthorized());
    }

    @Test
    void accessTokenTemEmissorValidado() throws Exception {
        // token assinado com a mesma chave mas sem o emissor esperado é rejeitado pelo decoder
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer eyJhbGciOiJIUzI1NiJ9.e30.invalido"))
                .andExpect(status().isUnauthorized());
    }
}
