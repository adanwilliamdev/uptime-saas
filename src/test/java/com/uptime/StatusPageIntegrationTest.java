package com.uptime;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;

/** Página de status pública (opt-in) e "verificar agora". */
class StatusPageIntegrationTest extends IntegrationTestBase {

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper mapper;

    private String registerAndLogin() throws Exception {
        String email = "user-" + UUID.randomUUID() + "@example.com";
        String creds = "{\"email\":\"" + email + "\",\"password\":\"supersecret123\"}";
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(creds))
                .andExpect(status().isCreated());
        String body = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content(creds))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(body).get("access_token").asText();
    }

    private String createMonitor(String token, String name) throws Exception {
        String body = mvc.perform(post("/api/v1/monitors").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"url\":\"https://example.com/segredo-interno\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(body).get("id").asText();
    }

    private static String slug() {
        return "s-" + UUID.randomUUID().toString().substring(0, 12);
    }

    private static String config(String slug, String title, String... monitorIds) {
        StringBuilder ids = new StringBuilder();
        for (String id : monitorIds) {
            ids.append(ids.length() == 0 ? "" : ",").append('"').append(id).append('"');
        }
        return "{\"slug\":\"" + slug + "\",\"title\":\"" + title + "\",\"monitor_ids\":[" + ids + "]}";
    }

    @Test
    void paginaPublicaMostraSoOsMonitoresEscolhidosENaoVazaDadosInternos() throws Exception {
        String token = registerAndLogin();
        String visible = createMonitor(token, "Site");
        createMonitor(token, "Painel-interno");
        String slug = slug();

        mvc.perform(put("/api/v1/status-page").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(config(slug, "Acme", visible)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.path").value("/status/" + slug))
                .andExpect(jsonPath("$.monitor_ids", hasSize(1)));

        // sem autenticação
        mvc.perform(get("/api/v1/public/status/" + slug))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Acme"))
                .andExpect(jsonPath("$.components", hasSize(1)))
                .andExpect(jsonPath("$.components[0].name").value("Site"))
                .andExpect(jsonPath("$.components[0].status").value("pending"))
                .andExpect(jsonPath("$.overall").value("unknown"))
                .andExpect(content().string(not(containsString("segredo-interno"))))
                .andExpect(content().string(not(containsString("Painel-interno"))));

        mvc.perform(get("/status/" + slug))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Acme")))
                .andExpect(content().string(containsString("Site")))
                .andExpect(content().string(not(containsString("segredo-interno"))));
    }

    @Test
    void enderecoMaiusculoEhNormalizadoEEnderecoInvalidoRetorna422() throws Exception {
        String token = registerAndLogin();
        String slug = slug();

        mvc.perform(put("/api/v1/status-page").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(config(slug.toUpperCase(), "", new String[0])))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value(slug));

        for (String invalid : new String[] {"ab", "-abc", "abc-", "com espaco", "a/b/c"}) {
            mvc.perform(put("/api/v1/status-page").header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON).content(config(invalid, "", new String[0])))
                    .andExpect(status().isUnprocessableEntity());
        }
    }

    @Test
    void enderecoEmUsoRetorna409EMonitorDeOutraContaRetorna422() throws Exception {
        String owner = registerAndLogin();
        String other = registerAndLogin();
        String slug = slug();
        String foreignMonitor = createMonitor(other, "De-outro");

        mvc.perform(put("/api/v1/status-page").header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON).content(config(slug, "", new String[0])))
                .andExpect(status().isOk());

        mvc.perform(put("/api/v1/status-page").header("Authorization", "Bearer " + other)
                        .contentType(MediaType.APPLICATION_JSON).content(config(slug, "", new String[0])))
                .andExpect(status().isConflict());

        mvc.perform(put("/api/v1/status-page").header("Authorization", "Bearer " + owner)
                        .contentType(MediaType.APPLICATION_JSON).content(config(slug, "", foreignMonitor)))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void desativarRemoveAPaginaELiberaOEndereco() throws Exception {
        String token = registerAndLogin();
        String monitor = createMonitor(token, "Site");
        String slug = slug();

        mvc.perform(put("/api/v1/status-page").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(config(slug, "", monitor)))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/v1/status-page").header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/public/status/" + slug)).andExpect(status().isNotFound());
        mvc.perform(get("/status/" + slug)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/status-page").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));

        // o endereço volta a ficar disponível para outra conta
        String other = registerAndLogin();
        mvc.perform(put("/api/v1/status-page").header("Authorization", "Bearer " + other)
                        .contentType(MediaType.APPLICATION_JSON).content(config(slug, "", new String[0])))
                .andExpect(status().isOk());
    }

    @Test
    void configuracaoDaPaginaExigeAutenticacao() throws Exception {
        mvc.perform(get("/api/v1/status-page")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/status-page").contentType(MediaType.APPLICATION_JSON)
                .content(config(slug(), "", new String[0]))).andExpect(status().isUnauthorized());
    }

    @Test
    void verificarAgoraAgendaChecagemEBloqueiaMonitorPausado() throws Exception {
        String token = registerAndLogin();
        String id = createMonitor(token, "Site");

        mvc.perform(post("/api/v1/monitors/" + id + "/check").header("Authorization", "Bearer " + token))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.id").value(id));

        mvc.perform(patch("/api/v1/monitors/" + id).header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"is_active\":false}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/monitors/" + id + "/check").header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict());

        // monitor de outra conta não é visível
        String other = registerAndLogin();
        mvc.perform(post("/api/v1/monitors/" + id + "/check").header("Authorization", "Bearer " + other))
                .andExpect(status().isNotFound());
    }
}
