package com.uptime;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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

class ApiIntegrationTest extends IntegrationTestBase {

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper mapper;

    private String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }

    private void register(String email) throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"supersecret123\"}"))
                .andExpect(status().isCreated());
    }

    private String login(String email) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"supersecret123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token_type").value("bearer"))
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(body).get("access_token").asText();
    }

    private String registerAndLogin() throws Exception {
        String email = uniqueEmail();
        register(email);
        return login(email);
    }

    private String createMonitor(String token, String name) throws Exception {
        String body = mvc.perform(post("/api/v1/monitors").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"url\":\"https://example.com/health\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("pending"))
                .andExpect(jsonPath("$.interval_seconds").value(60))
                .andExpect(jsonPath("$.is_active").value(true))
                .andReturn().getResponse().getContentAsString();
        JsonNode node = mapper.readTree(body);
        return node.get("id").asText();
    }

    @Test
    void registroDuplicadoRetorna400() throws Exception {
        String email = uniqueEmail();
        register(email);
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"supersecret123\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Email já cadastrado"));
    }

    @Test
    void senhaCurtaRetorna422() throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + uniqueEmail() + "\",\"password\":\"curta\"}"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void loginComSenhaErradaRetorna401() throws Exception {
        String email = uniqueEmail();
        register(email);
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"senha-errada-123\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Credenciais inválidas"));
    }

    @Test
    void meRequerTokenValido() throws Exception {
        String email = uniqueEmail();
        register(email);
        String token = login(email);

        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
        mvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer token-invalido"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void cicloDeVidaDoMonitor() throws Exception {
        String token = registerAndLogin();
        String id = createMonitor(token, "api-principal");

        mvc.perform(get("/api/v1/monitors").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("api-principal"));

        mvc.perform(patch("/api/v1/monitors/" + id).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"interval_seconds\":120,\"is_active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.interval_seconds").value(120))
                .andExpect(jsonPath("$.status").value("paused"));

        mvc.perform(patch("/api/v1/monitors/" + id).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"interval_seconds\":10}"))
                .andExpect(status().isUnprocessableEntity());

        mvc.perform(delete("/api/v1/monitors/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/monitors").header("Authorization", "Bearer " + token))
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void usuarioNaoAcessaMonitorDeOutro() throws Exception {
        String owner = registerAndLogin();
        String intruder = registerAndLogin();
        String id = createMonitor(owner, "privado");

        mvc.perform(get("/api/v1/monitors/" + id + "/uptime").header("Authorization", "Bearer " + intruder))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Monitor não encontrado"));
        mvc.perform(delete("/api/v1/monitors/" + id).header("Authorization", "Bearer " + intruder))
                .andExpect(status().isNotFound());
    }

    @Test
    void urlInvalidaRetorna422() throws Exception {
        String token = registerAndLogin();
        mvc.perform(post("/api/v1/monitors").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"x\",\"url\":\"ftp://nao-http\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail[0].message", containsString("http")));
    }

    @Test
    void uptimeHistoricoELogsVaziosParaMonitorNovo() throws Exception {
        String token = registerAndLogin();
        String id = createMonitor(token, "novo");

        mvc.perform(get("/api/v1/monitors/" + id + "/uptime").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total_checks").value(0))
                .andExpect(jsonPath("$.uptime_percent").value(0.0));
        mvc.perform(get("/api/v1/monitors/" + id + "/history").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.buckets", hasSize(0)));
        mvc.perform(get("/api/v1/monitors/" + id + "/logs").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/v1/monitors/" + id + "/incidents").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/v1/monitors/" + id + "/history?hours=0").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void urlDeRedeInternaRetorna422() throws Exception {
        String token = registerAndLogin();
        for (String url : new String[] {"http://localhost:8080/x", "http://169.254.169.254/latest", "http://10.0.0.1/"}) {
            mvc.perform(post("/api/v1/monitors").header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"ssrf\",\"url\":\"" + url + "\"}"))
                    .andExpect(status().isUnprocessableEntity());
        }
        mvc.perform(post("/api/v1/monitors").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"ok\",\"url\":\"https://example.com\","
                                + "\"notify_webhook_url\":\"http://127.0.0.1:9000/hook\"}"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void limiteDeMonitoresPorUsuario() throws Exception {
        String token = registerAndLogin();
        for (int i = 0; i < 3; i++) {
            createMonitor(token, "m" + i);
        }
        mvc.perform(post("/api/v1/monitors").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"extra\",\"url\":\"https://example.com/health\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void loginBloqueadoAposVariasFalhas() throws Exception {
        String email = uniqueEmail();
        register(email);
        for (int i = 0; i < 5; i++) {
            mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"" + email + "\",\"password\":\"senha-errada-123\"}"))
                    .andExpect(status().isUnauthorized());
        }
        // mesmo com a senha correta, fica bloqueado temporariamente
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"supersecret123\"}"))
                .andExpect(status().isTooManyRequests());
    }
}
