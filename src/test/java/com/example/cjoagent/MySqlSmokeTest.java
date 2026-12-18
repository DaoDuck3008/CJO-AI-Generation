package com.example.cjoagent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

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

import com.example.cjoagent.layer.application.port.outbound.CjoGenerationPort;
import com.example.cjoagent.layer.application.port.outbound.CjoGenerationPort.Node;
import com.example.cjoagent.layer.application.port.outbound.CjoGenerationPort.Result;
import com.example.cjoagent.layer.domain.enum_constant.ActivationNodeType;
import com.example.cjoagent.layer.domain.model.CjoDraft.Outcome;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;

@EnabledIfEnvironmentVariable(named = "CJO_DB_NAME", matches = "cjo_phase02_[a-z0-9_]+")
@SpringBootTest(properties = "cjo.generation.deepseek.api-key=smoke-test")
@AutoConfigureMockMvc
class MySqlSmokeTest {

    @Autowired private MockMvc mvc;

    @Autowired private JdbcTemplate jdbc;

    @Autowired private ObjectMapper json;

    @DynamicPropertySource
    static void useLocalSmokeDatabase(DynamicPropertyRegistry registry) {
        String database = System.getenv("CJO_DB_NAME");
        int port = Integer.parseInt(System.getenv().getOrDefault("CJO_DB_PORT", "33316"));
        registry.add(
                "spring.datasource.url", () -> "jdbc:mysql://127.0.0.1:" + port + "/" + database);
    }

    @Test
    void preparesConsultingZnsWithPersistedFieldMappings() throws Exception {
        var scenarioField =
                jdbc.queryForObject("SELECT id FROM cdp_fields WHERE code='scenario'", Long.class);
        var segmentResponse =
                mvc.perform(
                                post("/api/v1/segments")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {"name":"Khách tư vấn (smoke)","expression":{"mode":"ALL",
                                                  "conditions":[{"fieldId":%d,"operator":"EQ","values":["consulting"]}]}}
                                                """
                                                        .formatted(scenarioField)))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse();
        long segmentId = json.readTree(segmentResponse.getContentAsByteArray()).path("id").asLong();
        var path =
                mvc.perform(
                                post("/api/v1/cjo-drafts")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {"description":"zns:demo-consulting","segmentIds":[%d]}
                                                """
                                                        .formatted(segmentId)))
                        .andExpect(status().isAccepted())
                        .andReturn()
                        .getResponse()
                        .getHeader("Location");
        var expectedMappings =
                jdbc.queryForObject(
                        """
                        SELECT JSON_LENGTH(content, '$.variables') FROM template_versions v JOIN message_templates t
                            ON t.id=v.template_id AND t.current_version=v.version
                        WHERE t.seed_key='ZNS-demo-consulting'
                        """,
                        Integer.class);
        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(
                        () ->
                                mvc.perform(get(path))
                                        .andExpect(status().isOk())
                                        .andExpect(jsonPath("$.status").value("READY_FOR_REVIEW"))
                                        .andExpect(
                                                jsonPath(
                                                                "$.preview.nodeRequests[1].body.configuration.zns.fieldMappings.length()")
                                                        .value(expectedMappings)));
        mvc.perform(post(path + "/confirm"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void seedsCatalogAndConfirmsDraftWithoutDuplicatingNodes() throws Exception {
        assertThat(jdbc.queryForObject("SELECT DATABASE()", String.class))
                .isEqualTo(System.getenv("CJO_DB_NAME"));
        assertThat(jdbc.queryForList("SHOW TABLES", String.class))
                .contains(
                        "campaigns",
                        "prompt_versions",
                        "activations",
                        "activation_nodes",
                        "flyway_schema_history",
                        "cdp_fields",
                        "profile_imports",
                        "profile_import_rows")
                .doesNotContain(
                        "profiles",
                        "profile_revision_counter",
                        "profile_search_outbox",
                        "profile_search_indexes");
        assertAppliedMigrations();
        Long promptId =
                jdbc.queryForObject(
                        "SELECT id FROM prompt_versions WHERE version = 'v3'", Long.class);
        assertThat(promptId).isNotNull();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM campaigns", Integer.class))
                .isGreaterThanOrEqualTo(3);

        var scenarioField =
                jdbc.queryForObject("SELECT id FROM cdp_fields WHERE code='scenario'", Long.class);
        var segmentBody =
                mvc.perform(
                                post("/api/v1/segments")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {"name":"Khách bảo dưỡng (smoke)","expression":{"mode":"ALL",
                                                  "conditions":[{"fieldId":%d,"operator":"EQ","values":["maintenance"]}]}}
                                                """
                                                        .formatted(scenarioField)))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse();
        long segmentId = json.readTree(segmentBody.getContentAsByteArray()).path("id").asLong();
        long connectorId =
                jdbc.queryForObject(
                        "SELECT id FROM channel_connectors WHERE channel='EMAIL' AND demo=1 LIMIT"
                                + " 1",
                        Long.class);
        var templateKey = "smoke-step5-" + UUID.randomUUID();
        String templateInput =
                """
                {"channel":"EMAIL","code":"%s","content":{"name":"Nhắc bảo dưỡng","connectorId":%d,
                  "title":"Lịch bảo dưỡng","body":"<p>Nhắc lịch</p>","variables":[]}}
                """
                        .formatted(templateKey, connectorId);
        var createdTemplate =
                mvc.perform(
                                post("/api/v1/message-templates")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(templateInput))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse();
        long templateId =
                json.readTree(createdTemplate.getContentAsByteArray()).path("id").asLong();
        mvc.perform(
                        put("/api/v1/message-templates/{id}", templateId)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        templateInput.replace(
                                                "Lịch bảo dưỡng", "Lịch bảo dưỡng đã sửa")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2));

        mvc.perform(get("/api/v1/journey-catalog"))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.resources.segments.segment_" + segmentId + ".id")
                                .value((int) segmentId))
                .andExpect(
                        jsonPath("$.resources.templates['" + templateKey + "'].title")
                                .value("Lịch bảo dưỡng đã sửa"))
                .andExpect(
                        jsonPath("$.resources.templates['" + templateKey + "'].version").value(2))
                .andExpect(
                        jsonPath("$.resources.connections['" + connectorId + "'].secretRef")
                                .doesNotExist());
        String path =
                mvc.perform(
                                post("/api/v1/cjo-drafts")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {"description":"%s","segmentIds":[%d],"promptVersionId":%d}
                                                """
                                                        .formatted(
                                                                templateKey, segmentId, promptId)))
                        .andExpect(status().isAccepted())
                        .andReturn()
                        .getResponse()
                        .getHeader("Location");
        assertThat(path).isNotNull();

        await().atMost(Duration.ofSeconds(10))
                .untilAsserted(
                        () ->
                                mvc.perform(get(path))
                                        .andExpect(status().isOk())
                                        .andExpect(jsonPath("$.status").value("READY_FOR_REVIEW"))
                                        .andExpect(
                                                jsonPath("$.preview.segmentIds[0]")
                                                        .value(Long.toString(segmentId)))
                                        .andExpect(
                                                jsonPath(
                                                                "$.preview.nodeRequests[1].body.configuration.email.templateId")
                                                        .value((int) templateId))
                                        .andExpect(
                                                jsonPath(
                                                                "$.preview.nodeRequests[1].body.configuration.email.templateVersion")
                                                        .value(2)));
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(post(path + "/confirm"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CONFIRMED"));
        }

        String draftId = path.substring(path.lastIndexOf('/') + 1);
        assertThat(
                        jdbc.queryForObject(
                                "SELECT status FROM activations WHERE id = ?",
                                String.class,
                                draftId))
                .isEqualTo("CONFIRMED");
        assertThat(
                        jdbc.queryForList(
                                "SELECT type FROM activation_nodes WHERE activation_id = ?",
                                String.class,
                                draftId))
                .containsExactlyInAnyOrder("SCHEDULED", "EMAIL");
        assertThat(
                        jdbc.queryForObject(
                                """
                                SELECT JSON_EXTRACT(configuration, '$.email.connectorId')
                                FROM activation_nodes WHERE activation_id = ? AND type = 'EMAIL'
                                """,
                                Long.class,
                                draftId))
                .isEqualTo(connectorId);
        assertThat(
                        jdbc.queryForObject(
                                """
                                SELECT COUNT(*) FROM activation_nodes child
                                JOIN activation_nodes parent
                                  ON child.activation_id = parent.activation_id AND child.previous_id = parent.id
                                WHERE child.activation_id = ? AND child.type = 'EMAIL' AND parent.type = 'SCHEDULED'
                                """,
                                Integer.class,
                                draftId))
                .isEqualTo(1);
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "CJO_DB_NAME", matches = "cjo_phase02_legacy")
    void migratesHistoricalPocSchemaAndPreservesLegacyRows() {
        assertAppliedMigrations();
        assertThat(
                        jdbc.queryForObject(
                                "SELECT name FROM campaigns WHERE id = ?",
                                String.class,
                                "20000000-0000-4000-8000-000000000001"))
                .isEqualTo("Legacy smoke campaign");
        assertThat(
                        jdbc.queryForObject(
                                "SELECT content FROM prompt_versions WHERE id = 100", String.class))
                .isEqualTo("Legacy smoke prompt");
        var migrated =
                jdbc.queryForMap(
                        """
                        SELECT status, generation_model, prompt_tokens, completion_tokens, total_tokens,
                               JSON_UNQUOTE(JSON_EXTRACT(generation_usage, '$.source')) AS usage_source
                        FROM activations WHERE id = ?
                        """,
                        "20000000-0000-4000-8000-000000000002");
        assertThat(migrated)
                .containsEntry("status", "CONFIRMED")
                .containsEntry("generation_model", "legacy-model")
                .containsEntry("prompt_tokens", 30)
                .containsEntry("completion_tokens", 20)
                .containsEntry("total_tokens", 50)
                .containsEntry("usage_source", "fixture");
        assertThat(
                        jdbc.queryForObject(
                                "SELECT updated_at = created_at FROM activations WHERE id = ?",
                                Boolean.class,
                                "20000000-0000-4000-8000-000000000002"))
                .isTrue();
        assertThat(
                        jdbc.queryForObject(
                                "SELECT status FROM activations WHERE id = ?",
                                String.class,
                                "20000000-0000-4000-8000-000000000003"))
                .isEqualTo("DRAFT");
        var node =
                jdbc.queryForMap(
                        "SELECT name, zns_template_id FROM activation_nodes WHERE id = ?",
                        "20000000-0000-4000-8000-000000000004");
        assertThat(node)
                .containsEntry("name", "Legacy start")
                .containsEntry("zns_template_id", null);
    }

    private void assertAppliedMigrations() {
        assertThat(
                        jdbc.queryForList(
                                """
                                SELECT version FROM flyway_schema_history
                                WHERE version IS NOT NULL AND success = true AND type <> 'BASELINE'
                                ORDER BY installed_rank
                                """,
                                String.class))
                .containsSubsequence("1", "2", "3", "4");
        assertThat(
                        jdbc.queryForObject(
                                """
                                SELECT COUNT(*) FROM flyway_schema_history
                                WHERE version IN ('1', '2', '3', '4')
                                """,
                                Integer.class))
                .isEqualTo(4);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FakeGeneration {
        @Bean
        @Primary
        CjoGenerationPort smokeGenerationPort() {
            var config = JsonNodeFactory.instance.objectNode();
            config.putObject("scheduled").put("startAt", "2027-01-15T01:00:00Z");
            var start =
                    new Node(
                            "start",
                            null,
                            null,
                            ActivationNodeType.SCHEDULED,
                            "Start",
                            null,
                            config);
            return (description, prompt, resources) -> {
                assertThat(resources.segments()).hasSize(1);
                boolean zns = description.startsWith("zns:");
                var channel =
                        new Node(
                                "send",
                                "start",
                                null,
                                zns ? ActivationNodeType.ZNS : ActivationNodeType.EMAIL,
                                "Send",
                                zns ? description.substring("zns:".length()) : description,
                                null);
                return new Result(
                        Outcome.GENERATED,
                        "MySQL smoke journey",
                        resources.segments().keySet().iterator().next(),
                        List.of(start, channel),
                        List.of());
            };
        }
    }
}
