package com.example.cjoagent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.List;
import com.example.cjoagent.layer.application.port.outbound.CjoGenerationPort;
import com.example.cjoagent.layer.application.port.outbound.CjoGenerationPort.Node;
import com.example.cjoagent.layer.application.port.outbound.CjoGenerationPort.Result;
import com.example.cjoagent.layer.domain.enum_constant.ActivationNodeType;
import com.example.cjoagent.layer.domain.model.CjoDraft.Outcome;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@EnabledIfEnvironmentVariable(named = "CJO_DB_NAME", matches = "cjo_phase02_[a-z0-9_]+")
@SpringBootTest(properties = "cjo.generation.deepseek.api-key=smoke-test")
@AutoConfigureMockMvc
class MySqlSmokeTest {
    private static final String SEGMENT = "cntt_quan_tam";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper json;

    @DynamicPropertySource
    static void useLocalSmokeDatabase(DynamicPropertyRegistry registry) {
        String database = System.getenv("CJO_DB_NAME");
        int port = Integer.parseInt(System.getenv().getOrDefault("CJO_DB_PORT", "33316"));
        registry.add("spring.datasource.url", () -> "jdbc:mysql://127.0.0.1:" + port + "/" + database);
    }

    @Test
    void seedsCatalogAndConfirmsDraftWithoutDuplicatingNodes() throws Exception {
        assertThat(jdbc.queryForObject("SELECT DATABASE()", String.class)).isEqualTo(System.getenv("CJO_DB_NAME"));
        assertThat(jdbc.queryForList("SHOW TABLES", String.class))
                .contains("campaigns", "prompt_versions", "activations", "activation_nodes", "flyway_schema_history",
                        "cdp_fields", "profile_imports", "profile_import_rows")
                .doesNotContain("profiles", "profile_revision_counter", "profile_search_outbox", "profile_search_indexes");
        assertAppliedMigrations();
        Long promptId = jdbc.queryForObject("SELECT id FROM prompt_versions WHERE version = 'v3'", Long.class);
        assertThat(promptId).isNotNull();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM campaigns", Integer.class)).isGreaterThanOrEqualTo(3);

        var catalogResponse = mvc.perform(get("/api/v1/journey-catalog"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resources.segments." + SEGMENT + ".id").isNotEmpty())
                .andReturn().getResponse();
        String segmentId = json.readTree(catalogResponse.getContentAsByteArray())
                .path("resources").path("segments").path(SEGMENT).path("id").asText();
        String path = mvc.perform(post("/api/v1/cjo-drafts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"description":"CJO MySQL smoke test","segmentIds":["%s"],"promptVersionId":%d}
                                """.formatted(segmentId, promptId)))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getHeader("Location");
        assertThat(path).isNotNull();

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                mvc.perform(get(path))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.status").value("READY_FOR_REVIEW"))
                        .andExpect(jsonPath("$.preview.nodeRequests[1].body.emailTemplateId").exists()));
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(post(path + "/confirm"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CONFIRMED"));
        }

        String draftId = path.substring(path.lastIndexOf('/') + 1);
        assertThat(jdbc.queryForObject("SELECT status FROM activations WHERE id = ?", String.class, draftId))
                .isEqualTo("CONFIRMED");
        assertThat(jdbc.queryForList("SELECT type FROM activation_nodes WHERE activation_id = ?", String.class, draftId))
                .containsExactlyInAnyOrder("SCHEDULED", "EMAIL");
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM activation_nodes child
                JOIN activation_nodes parent
                  ON child.activation_id = parent.activation_id AND child.previous_id = parent.id
                WHERE child.activation_id = ? AND child.type = 'EMAIL' AND parent.type = 'SCHEDULED'
                """, Integer.class, draftId)).isEqualTo(1);
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "CJO_DB_NAME", matches = "cjo_phase02_legacy")
    void migratesHistoricalPocSchemaAndPreservesLegacyRows() {
        assertAppliedMigrations();
        assertThat(jdbc.queryForObject("SELECT name FROM campaigns WHERE id = ?", String.class,
                "20000000-0000-4000-8000-000000000001")).isEqualTo("Legacy smoke campaign");
        assertThat(jdbc.queryForObject("SELECT content FROM prompt_versions WHERE id = 100", String.class))
                .isEqualTo("Legacy smoke prompt");
        var migrated = jdbc.queryForMap("""
                SELECT status, generation_model, prompt_tokens, completion_tokens, total_tokens,
                       JSON_UNQUOTE(JSON_EXTRACT(generation_usage, '$.source')) AS usage_source
                FROM activations WHERE id = ?
                """, "20000000-0000-4000-8000-000000000002");
        assertThat(migrated).containsEntry("status", "CONFIRMED")
                .containsEntry("generation_model", "legacy-model")
                .containsEntry("prompt_tokens", 30)
                .containsEntry("completion_tokens", 20)
                .containsEntry("total_tokens", 50)
                .containsEntry("usage_source", "fixture");
        assertThat(jdbc.queryForObject("SELECT updated_at = created_at FROM activations WHERE id = ?", Boolean.class,
                "20000000-0000-4000-8000-000000000002")).isTrue();
        assertThat(jdbc.queryForObject("SELECT status FROM activations WHERE id = ?", String.class,
                "20000000-0000-4000-8000-000000000003")).isEqualTo("DRAFT");
        var node = jdbc.queryForMap("SELECT name, zns_template_id FROM activation_nodes WHERE id = ?",
                "20000000-0000-4000-8000-000000000004");
        assertThat(node).containsEntry("name", "Legacy start").containsEntry("zns_template_id", null);
    }

    private void assertAppliedMigrations() {
        assertThat(jdbc.queryForList("""
                SELECT version FROM flyway_schema_history
                WHERE version IS NOT NULL AND success = true AND type <> 'BASELINE'
                ORDER BY installed_rank
                """, String.class)).containsSubsequence("1", "2", "3", "4");
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM flyway_schema_history
                WHERE version IN ('1', '2', '3', '4')
                """, Integer.class)).isEqualTo(4);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FakeGeneration {
        @Bean
        @Primary
        CjoGenerationPort smokeGenerationPort() {
            var config = JsonNodeFactory.instance.objectNode();
            config.putObject("scheduled").put("startAt", "2027-01-15T01:00:00Z");
            var start = new Node("start", null, null, ActivationNodeType.SCHEDULED, "Start", null, config);
            var email = new Node("email", "start", null, ActivationNodeType.EMAIL, "Email", "gioi_thieu_cntt", null);
            return (description, prompt, resources) ->
                    new Result(Outcome.GENERATED, "MySQL smoke journey", SEGMENT, List.of(start, email), List.of());
        }
    }
}
