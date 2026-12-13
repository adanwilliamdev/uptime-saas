package com.uptime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.uptime.config.UptimeProperties;

class AuthTokensIntegrationTest extends IntegrationTestBase {

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper mapper;

    @Autowired
    JwtEncoder jwtEncoder;

    @Autowired
    UptimeProperties props;

    private JsonNode postJson(String path, String json, int expectedStatus) throws Exception {
        String body = mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().is(expectedStatus)).andReturn().getResponse().getContentAsString();
        return body.isBlank() ? null : mapper.readTree(body);
    }

    private JsonNode registerAndLogin(String[] userIdOut) throws Exception {
        String email = "tok-" + UUID.randomUUID() + "@example.com";
        String creds = "{\"email\":\"" + email + "\",\"password\":\"supersecret123\"}";
        JsonNode user = postJson("/api/v1/auth/register", creds, 201);
        userIdOut[0] = user.get("id").asText();
        return postJson("/api/v1/auth/login", creds, 200);
    }

    private static String refreshBody(String token) {
        return "{\"refresh_token\":\"" + token + "\"}";
    }

    private int meStatus(String accessToken) throws Exception {
        return mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + accessToken))
                .andReturn().getResponse().getStatus();
    }

    private String jwt(String userId, String issuer, List<String> audience) {
        Instant now = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder().subject(userId).issuedAt(now)
                .expiresAt(now.plusSeconds(300));
        if (issuer != null) {
            claims.issuer(issuer);
        }
        if (audience != null) {
            claims.audience(audience);
        }
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                claims.build())).getTokenValue();
    }

    @Test
    void loginDevolveAccessERefreshToken() throws Exception {
        JsonNode tokens = registerAndLogin(new String[1]);
        assertThat(tokens.get("access_token").asText()).isNotBlank();
        assertThat(tokens.get("refresh_token").asText()).isNotBlank();
        assertThat(tokens.get("expires_in").asLong())
                .isEqualTo(props.security().accessTokenExpireMinutes() * 60L);
    }

    @Test
    void refreshRotacionaEReusoRevogaTodasAsSessoes() throws Exception {
        JsonNode first = registerAndLogin(new String[1]);
        String r1 = first.get("refresh_token").asText();

        JsonNode second = postJson("/api/v1/auth/refresh", refreshBody(r1), 200);
        String r2 = second.get("refresh_token").asText();
        assertThat(r2).isNotEqualTo(r1);
        assertThat(meStatus(second.get("access_token").asText())).isEqualTo(200);

        // reuso do token já consumido: recusado e derruba também o token novo
        postJson("/api/v1/auth/refresh", refreshBody(r1), 401);
        postJson("/api/v1/auth/refresh", refreshBody(r2), 401);
    }

    @Test
    void logoutRevogaORefreshToken() throws Exception {
        String r1 = registerAndLogin(new String[1]).get("refresh_token").asText();
        postJson("/api/v1/auth/logout", refreshBody(r1), 204);
        postJson("/api/v1/auth/refresh", refreshBody(r1), 401);
    }

    @Test
    void refreshTokenInventadoOuVazioEhRecusado() throws Exception {
        postJson("/api/v1/auth/refresh", refreshBody("token-que-nao-existe"), 401);
        postJson("/api/v1/auth/refresh", "{\"refresh_token\":\"\"}", 422);
    }

    @Test
    void jwtSemEmissorOuComAudienciaErradaEhRejeitado() throws Exception {
        String[] userId = new String[1];
        registerAndLogin(userId);
        String issuer = props.security().issuer();
        String audience = props.security().audience();

        assertThat(meStatus(jwt(userId[0], issuer, List.of(audience)))).isEqualTo(200);
        assertThat(meStatus(jwt(userId[0], null, List.of(audience)))).isEqualTo(401);
        assertThat(meStatus(jwt(userId[0], "outro-emissor", List.of(audience)))).isEqualTo(401);
        assertThat(meStatus(jwt(userId[0], issuer, null))).isEqualTo(401);
        assertThat(meStatus(jwt(userId[0], issuer, List.of("outra-audiencia")))).isEqualTo(401);
    }
}
