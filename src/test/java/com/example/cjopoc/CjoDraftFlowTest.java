package com.example.cjopoc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.example.cjopoc.layer.application.port.outbound.CjoGenerationPort;
import com.example.cjopoc.layer.application.port.outbound.CjoGenerationPort.Node;
import com.example.cjopoc.layer.application.port.outbound.CjoGenerationPort.Result;
import com.example.cjopoc.layer.domain.enum_constant.ActivationNodeType;
import com.example.cjopoc.layer.domain.model.CjoDraft.Outcome;
import com.example.cjopoc.layer.infrastructure.adapter.outbound.local.FixtureCjoGenerator;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestExecutionListeners;
import org.springframework.test.context.support.DependencyInjectionTestExecutionListener;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "spring.sql.init.mode=never")
@AutoConfigureMockMvc
@TestExecutionListeners(DependencyInjectionTestExecutionListener.class)
class CjoDraftFlowTest {
    private static final String DRAFTS = "/api/v1/cjo-drafts";

    @Autowired private MockMvc http;
    @Autowired private ObjectMapper json;
    @Autowired private JdbcTemplate jdbc;
    private static final String MISSING_PARENT = "Kịch bản test có tham chiếu node cha không tồn tại";

    @TestConfiguration(proxyBeanMethods = false)
    static class MalformedFixtureConfiguration {
        @Bean
        @Primary
        CjoGenerationPort generationWithMalformedFixture(FixtureCjoGenerator fixtures, ObjectMapper mapper) throws Exception {
            var start = mapper.readTree("{\"scheduled\":{\"startAt\":\"2027-01-15T01:00:00Z\"}}");
            var malformed = new Result(Outcome.GENERATED, "Tham chiếu sai", "cntt_quan_tam",
                    List.of(new Node("start", null, null, ActivationNodeType.SCHEDULED, "Bắt đầu", null, start),
                            new Node("next", "missing", null, ActivationNodeType.EMAIL, "Email", "gioi_thieu_cntt", null)),
                    List.of());
            return (description, prompt, resources) -> description.equals(MISSING_PARENT)
                    ? malformed : fixtures.generate(description, prompt, resources);
        }
    }

    @DynamicPropertySource
    static void initializeDatabase(DynamicPropertyRegistry registry) throws Exception {
        var url = "jdbc:h2:mem:cjo_flow;MODE=MySQL;DB_CLOSE_DELAY=-1";
        try (var connection = DriverManager.getConnection(url, "sa", "")) {
            var schema = new ClassPathResource("schema.sql").getContentAsString(StandardCharsets.UTF_8)
                    .replace(") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4", ")")
                    .replace(" JSON", " TEXT");
            ScriptUtils.executeSqlScript(connection, new ByteArrayResource(schema.getBytes(StandardCharsets.UTF_8)));
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("data.sql"));
        }
        registry.add("spring.datasource.url", () -> url);
        registry.add("spring.datasource.username", () -> "sa");
        registry.add("spring.datasource.password", () -> "");
    }

    @Test
    void producesTheThreeReferencePayloadsAndConfirmsEachOnce() throws Exception {
        for (String fixtureName : List.of("01-click", "02-view", "03-sent-success")) {
            var fixture = fixture(fixtureName);
            var id = submit(fixture.path("input"));
            var draft = awaitResult(id);
            var expected = fixture.path("expected");
            assertThat(draft.path("status").asText()).isEqualTo("READY_FOR_REVIEW");
            assertThat(draft.path("promptVersionId").asLong()).isPositive();
            comparePreview(id, draft.path("preview"), expected);
            assertThat(nodeCount(id)).isZero();

            var confirmed = parse(http.perform(post(DRAFTS + "/{id}/confirm", id))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray());
            assertThat(confirmed.path("status").asText()).isEqualTo("DRAFT");
            assertThat(confirmed.path("preview")).isEqualTo(draft.path("preview"));
            http.perform(post(DRAFTS + "/{id}/confirm", id)).andExpect(status().isOk());
            assertThat(nodeCount(id)).isEqualTo(expected.path("nodeRequests").size());
        }
    }

    @Test
    void blocksBothNegativeFixturesWithTheirReasons() throws Exception {
        for (String fixtureName : List.of("04-missing-false", "05-unsupported-channel")) {
            var fixture = fixture(fixtureName);
            var id = submit(fixture.path("input"));
            var draft = awaitResult(id);
            var expected = fixture.path("expected");
            assertThat(draft.path("status").asText()).isEqualTo(expected.path("modelStatus").asText());
            assertThat(draft.path("preview").path("issue").asText()).isEqualTo(expected.path("issue").asText());
            http.perform(post(DRAFTS + "/{id}/confirm", id)).andExpect(status().isConflict());
            assertThat(nodeCount(id)).isZero();
        }
    }

    @Test
    void rejectsGenerationWithAMissingParent() throws Exception {
        var id = submit(json.createObjectNode().put("description", MISSING_PARENT));
        var draft = awaitResult(id);
        assertThat(draft.path("status").asText()).isEqualTo("FAILED");
        assertThat(draft.path("error").asText()).contains("missing");
        http.perform(post(DRAFTS + "/{id}/confirm", id)).andExpect(status().isConflict());
        assertThat(nodeCount(id)).isZero();
    }

    @Test
    void rollsBackEarlierNodesWhenAnInsertFails() throws Exception {
        var id = submit(fixture("01-click").path("input"));
        assertThat(awaitResult(id).path("status").asText()).isEqualTo("READY_FOR_REVIEW");
        jdbc.execute("""
                ALTER TABLE activation_nodes ADD CONSTRAINT test_block_check
                CHECK (activation_id <> '%s' OR type <> 'CHECK_INTERACTION')
                """.formatted(id));
        try {
            assertThatThrownBy(() -> http.perform(post(DRAFTS + "/{id}/confirm", id)))
                    .hasRootCauseInstanceOf(org.h2.jdbc.JdbcSQLIntegrityConstraintViolationException.class);
            assertThat(nodeCount(id)).isZero();
            assertThat(read(id).path("status").asText()).isEqualTo("READY_FOR_REVIEW");
        } finally {
            jdbc.execute("ALTER TABLE activation_nodes DROP CONSTRAINT test_block_check");
        }
        http.perform(post(DRAFTS + "/{id}/confirm", id)).andExpect(status().isOk());
        assertThat(nodeCount(id)).isEqualTo(6);
    }

    private void comparePreview(String id, JsonNode actual, JsonNode expected) {
        assertThat(actual.path("activationRequest")).isEqualTo(expected.path("activationRequest"));
        assertThat(actual.path("segmentKey")).isEqualTo(expected.path("segmentKey"));
        assertThat(actual.path("modelStatus")).isEqualTo(expected.path("modelStatus"));
        var expectedNodes = expected.path("nodeRequests");
        var actualNodes = actual.path("nodeRequests");
        assertThat(actualNodes.size()).isEqualTo(expectedNodes.size());
        Map<String, String> normalizedIds = new HashMap<>();
        for (int index = 0; index < expectedNodes.size(); index++) {
            assertThat(actualNodes.get(index).path("nodeKey")).isEqualTo(expectedNodes.get(index).path("nodeKey"));
            normalizedIds.put(actualNodes.get(index).path("referenceId").asText(),
                    expectedNodes.get(index).path("referenceId").asText());
        }
        for (int index = 0; index < expectedNodes.size(); index++) {
            var expectedBody = expectedNodes.get(index).path("body");
            ObjectNode actualBody = actualNodes.get(index).path("body").deepCopy();
            assertThat(actualBody.path("activationId").asText()).isEqualTo(id);
            actualBody.put("activationId", expectedBody.path("activationId").asText());
            if (!actualBody.path("previousId").isNull()) {
                actualBody.put("previousId", normalizedIds.get(actualBody.path("previousId").asText()));
            }
            assertThat(actualBody).isEqualTo(expectedBody);
        }
    }

    private JsonNode fixture(String name) throws Exception {
        return json.readTree(Path.of("demo", "cases", name + ".json").toFile());
    }

    private String submit(JsonNode input) throws Exception {
        return parse(http.perform(post(DRAFTS).contentType(MediaType.APPLICATION_JSON).content(input.toString()))
                .andExpect(status().isAccepted()).andReturn().getResponse().getContentAsByteArray()).path("id").asText();
    }

    private JsonNode awaitResult(String id) throws Exception {
        long deadline = System.nanoTime() + java.time.Duration.ofSeconds(5).toNanos();
        var pending = Set.of("PENDING", "RUNNING");
        while (System.nanoTime() < deadline) {
            var draft = read(id);
            if (!pending.contains(draft.path("status").asText())) {
                return draft;
            }
            Thread.sleep(25);
        }
        throw new AssertionError("Worker did not finish draft " + id);
    }

    private JsonNode read(String id) throws Exception {
        return parse(http.perform(get(DRAFTS + "/{id}", id)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray());
    }

    private JsonNode parse(byte[] data) throws Exception {
        return json.readTree(data);
    }

    private int nodeCount(String id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM activation_nodes WHERE activation_id = ?", Integer.class, id);
    }
}
