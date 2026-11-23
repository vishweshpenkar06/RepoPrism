package com.vishwesh.repoprism.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.vishwesh.repoprism.TestcontainersConfiguration;
import com.vishwesh.repoprism.support.TestFakes;
import jakarta.servlet.http.HttpServletResponse;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(
    properties = {
      "spring.ai.model.embedding=none",
      "repoprism.embedding.warmup=false",
      "repoprism.security.api-key-required=true",
      "repoprism.security.bootstrap-api-key=test-secret-key",
      "repoprism.security.api-key-cache-ttl=0s",
      "repoprism.rate-limit.enabled=false"
    })
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestFakes.class})
class SecurityFilterTests {

  @Autowired private MockMvc mvc;
  @Autowired private JdbcClient jdbc;
  @Autowired private JsonMapper jsonMapper;

  @BeforeEach
  void reset() {
    jdbc.sql("TRUNCATE TABLE repository, ingestion_job RESTART IDENTITY CASCADE").update();
    jdbc.sql("UPDATE api_key SET revoked = false").update();
    jdbc.sql("DELETE FROM api_key WHERE label <> 'bootstrap'").update();
  }

  @Test
  void rejectsMissingApiKey() throws Exception {
    mvc.perform(get("/api/v1/repos"))
        .andExpect(status().isUnauthorized())
        .andExpect(jsonPath("$.title").value("Unauthorized"));
  }

  @Test
  void rejectsWrongApiKey() throws Exception {
    mvc.perform(get("/api/v1/repos").header(ApiKeyFilter.HEADER, "nope"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void acceptsValidApiKey() throws Exception {
    mvc.perform(get("/api/v1/repos").header(ApiKeyFilter.HEADER, "test-secret-key"))
        .andExpect(status().isOk());
  }

  @Test
  void excludesActuatorEndpoints() throws Exception {
    mvc.perform(get("/actuator/health")).andExpect(status().isOk());
  }

  @Test
  void servesTheStaticChatPageWithoutAnApiKey() throws Exception {
    mvc.perform(get("/index.html"))
        .andExpect(status().isOk())
        .andExpect(content().string(Matchers.containsString("RepoPrism")));
  }

  @Test
  void rejectsRevokedApiKey() throws Exception {
    jdbc.sql("UPDATE api_key SET revoked = true WHERE label = 'bootstrap'").update();

    mvc.perform(get("/api/v1/repos").header(ApiKeyFilter.HEADER, "test-secret-key"))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void readOnlyKeyCannotMutateRepositoriesOrManageKeys() throws Exception {
    String readOnly = createKey("read-only-test", "READ_ONLY");

    mvc.perform(get("/api/v1/repos").header(ApiKeyFilter.HEADER, readOnly))
        .andExpect(status().isOk());

    mvc.perform(
            post("/api/v1/repos")
                .header(ApiKeyFilter.HEADER, readOnly)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"url\":\"https://github.com/acme/demo\"}"))
        .andExpect(status().isForbidden());

    mvc.perform(get("/api/v1/admin/keys").header(ApiKeyFilter.HEADER, readOnly))
        .andExpect(status().isForbidden());
  }

  @Test
  void adminCanCreateListAndRevokeKeys() throws Exception {
    String admin = createKey("admin-test", "ADMIN");

    JsonNode list =
        jsonMapper.readTree(
            mvc.perform(get("/api/v1/admin/keys").header(ApiKeyFilter.HEADER, admin))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
    assertThat(list.size()).isGreaterThanOrEqualTo(2);

    JsonNode created =
        jsonMapper.readTree(
            mvc.perform(
                    post("/api/v1/admin/keys")
                        .header(ApiKeyFilter.HEADER, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"revoke-me\",\"role\":\"READ_ONLY\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.key").isString())
                .andReturn()
                .getResponse()
                .getContentAsString());
    long id = created.path("id").asLong();
    String rawKey = created.path("key").asText();

    mvc.perform(post("/api/v1/admin/keys/" + id + "/revoke").header(ApiKeyFilter.HEADER, admin))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.revoked").value(true));

    mvc.perform(get("/api/v1/repos").header(ApiKeyFilter.HEADER, rawKey))
        .andExpect(status().isUnauthorized());
  }

  @Test
  void revokingUnknownKeyReturnsNotFound() throws Exception {
    mvc.perform(
            post("/api/v1/admin/keys/999/revoke").header(ApiKeyFilter.HEADER, "test-secret-key"))
        .andExpect(status().isNotFound());
  }

  @Test
  void exposesPrometheusMetricsWithoutApiKey() throws Exception {
    mvc.perform(get("/actuator/prometheus"))
        .andExpect(status().isOk())
        .andExpect(content().string(Matchers.containsString("jvm_memory_used_bytes")))
        .andExpect(content().string(Matchers.containsString("repoprism_cache_hits_total")));
  }

  @Test
  void storesOnlyTheHash() {
    String stored =
        jdbc.sql("SELECT key_hash FROM api_key WHERE label = 'bootstrap'")
            .query(String.class)
            .single();

    assertThat(stored).isNotEqualTo("test-secret-key").hasSize(64);
    assertThat(stored).isEqualTo(ApiKeyService.hash("test-secret-key"));
  }

  private String createKey(String label, String role) throws Exception {
    String body =
        mvc.perform(
                post("/api/v1/admin/keys")
                    .header(ApiKeyFilter.HEADER, "test-secret-key")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"label\":\"" + label + "\",\"role\":\"" + role + "\"}"))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return jsonMapper.readTree(body).path("key").asText();
  }

  @Test
  void propagatesSafeRequestIdAndGeneratesForUnsafeValues() throws Exception {
    mvc.perform(
            get("/api/v1/repos")
                .header(ApiKeyFilter.HEADER, "test-secret-key")
                .header(RequestIdFilter.HEADER, "req-123"))
        .andExpect(status().isOk())
        .andExpect(header().string(RequestIdFilter.HEADER, "req-123"));

    String generated =
        mvc.perform(
                get("/api/v1/repos")
                    .header(ApiKeyFilter.HEADER, "test-secret-key")
                    .header(RequestIdFilter.HEADER, "bad id with spaces"))
            .andReturn()
            .getResponse()
            .getHeader(RequestIdFilter.HEADER);
    assertThat(generated).matches("[0-9a-f-]{36}");
    assertThat(HttpServletResponse.SC_OK).isEqualTo(200);
  }
}
