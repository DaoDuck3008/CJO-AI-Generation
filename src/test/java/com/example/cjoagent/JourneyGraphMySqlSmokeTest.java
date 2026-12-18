package com.example.cjoagent;

import static com.example.cjoagent.layer.domain.enum_constant.ActivationNodeType.*;
import static com.example.cjoagent.layer.domain.model.JourneyGraph.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.example.cjoagent.layer.application.port.outbound.JourneyGraphRepositoryPort;
import com.example.cjoagent.layer.domain.model.JourneyGraph;
import com.example.cjoagent.layer.domain.model.JourneyNodeConfig;
import com.example.cjoagent.layer.domain.model.JourneyNodeConfig.ConditionPath;
import com.example.cjoagent.layer.domain.model.SegmentFilter;

@EnabledIfEnvironmentVariable(named = "CJO_DB_NAME", matches = "cjo_phase02_(phase04_graph|legacy)")
@SpringBootTest(properties = "cjo.generation.deepseek.api-key=smoke-test")
@AutoConfigureMockMvc
class JourneyGraphMySqlSmokeTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired JourneyGraphRepositoryPort graphs;
    @Autowired MockMvc mvc;

    @DynamicPropertySource
    static void useLocalSmokeDatabase(DynamicPropertyRegistry registry) {
        var database = System.getenv("CJO_DB_NAME");
        int port = Integer.parseInt(System.getenv().getOrDefault("CJO_DB_PORT", "33441"));
        registry.add(
                "spring.datasource.url", () -> "jdbc:mysql://127.0.0.1:" + port + "/" + database);
    }

    @Test
    void roundTripsTheTwoGraphsAndRollsBackInvalidEdges() {
        var campaign =
                jdbc.queryForObject("SELECT id FROM campaigns ORDER BY id LIMIT 1", String.class);
        var journey = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO journeys (id, campaign_id, name) VALUES (?, ?, ?)",
                journey.toString(),
                campaign,
                "Journey thử");
        assertThat(
                        jdbc.queryForObject(
                                "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '7' AND"
                                        + " success",
                                Integer.class))
                .isEqualTo(1);
        assertThat(graphs.findGraph(journey, Kind.DRAFT)).isEmpty();

        var starter =
                new Node(
                        UUID.randomUUID(),
                        SCHEDULED,
                        "Bắt đầu",
                        new Position(12.5, -8),
                        new JourneyNodeConfig.Scheduled(
                                Instant.parse("2027-01-01T00:00:00.123456Z")));
        var firstPath = new ConditionPath(UUID.randomUUID(), "Nhánh một", null);
        var secondPath = new ConditionPath(UUID.randomUUID(), "Nhánh hai", null);
        var check =
                new Node(
                        UUID.randomUUID(),
                        CHECK_CONDITION,
                        "Kiểm tra",
                        new Position(70, 200),
                        new JourneyNodeConfig.CheckCondition(List.of(secondPath, firstPath)));
        var edge = new Edge(starter.id(), NEXT, check.id(), false);
        var terminal = new Edge(check.id(), NOT_MATCHING, null, true);
        var draft =
                new JourneyGraph(
                        new Metadata(DEFAULT_TIME_ZONE, List.of(19L), Map.of()),
                        List.of(starter, check),
                        List.of(edge, terminal));
        graphs.replaceGraph(journey, Kind.DRAFT, draft);

        var profileCondition =
                new SegmentFilter(
                        SegmentFilter.Mode.ALL,
                        List.of(
                                new SegmentFilter.Condition(
                                        1, SegmentFilter.Operator.EQ, List.of("Hà Nội"))));
        var publishedOnly = UUID.randomUUID();
        var published =
                new JourneyGraph(
                        new Metadata("UTC", List.of(19L), Map.of(19L, profileCondition)),
                        List.of(
                                starter,
                                new Node(
                                        publishedOnly,
                                        WAIT_DURATION,
                                        "Chờ",
                                        new Position(0, 0),
                                        new JourneyNodeConfig.WaitDuration(2, "DAYS"))),
                        List.of(new Edge(starter.id(), NEXT, publishedOnly, false)));
        graphs.replaceGraph(journey, Kind.PUBLISHED, published);

        assertGraph(journey, Kind.DRAFT, draft);
        assertGraph(journey, Kind.PUBLISHED, published);

        assertThatThrownBy(
                        () ->
                                graphs.replaceGraph(
                                        journey,
                                        Kind.DRAFT,
                                        new JourneyGraph(
                                                draft.metadata(),
                                                draft.nodes(),
                                                List.of(
                                                        new Edge(
                                                                starter.id(),
                                                                NEXT,
                                                                publishedOnly,
                                                                false)))))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(
                        () ->
                                graphs.replaceGraph(
                                        journey,
                                        Kind.DRAFT,
                                        new JourneyGraph(
                                                draft.metadata(),
                                                draft.nodes(),
                                                List.of(edge, edge))))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(
                        () ->
                                graphs.replaceGraph(
                                        journey,
                                        Kind.DRAFT,
                                        new JourneyGraph(
                                                draft.metadata(),
                                                draft.nodes(),
                                                List.of(
                                                        new Edge(
                                                                starter.id(),
                                                                NEXT,
                                                                check.id(),
                                                                true)))))
                .isInstanceOfSatisfying(
                        UncategorizedSQLException.class,
                        ex -> assertThat(ex.getSQLException().getErrorCode()).isEqualTo(3819));

        assertGraph(journey, Kind.DRAFT, draft);
        assertGraph(journey, Kind.PUBLISHED, published);
    }

    @Test
    void validatesTheGraphThroughMvcAgainstPersistedSegmentAndTemplate() throws Exception {
        var segmentName = "Segment smoke " + UUID.randomUUID();
        jdbc.update(
                "INSERT INTO segments (name, expression) VALUES (?, ?)",
                segmentName,
                """
                {"mode":"ALL","conditions":[]}
                """);
        long segment =
                jdbc.queryForObject(
                        "SELECT id FROM segments WHERE name = ?", Long.class, segmentName);
        var email =
                jdbc.queryForMap(
                        """
                        SELECT c.id AS connector, t.id AS template, t.current_version AS version
                        FROM channel_connectors c JOIN message_templates t ON c.channel = t.channel
                        JOIN template_versions v ON t.id = v.template_id AND v.version = t.current_version
                        WHERE c.channel = 'EMAIL' AND c.demo = 1 AND v.connector_id = c.id
                        ORDER BY t.id LIMIT 1
                        """);
        var starter = UUID.randomUUID();
        var send = UUID.randomUUID();
        var check = UUID.randomUUID();
        var graph =
                """
                {
                  "mode": "PUBLISH",
                  "graph": {
                    "segmentIds": [%d],
                    "nodes": [
                      {"id":"%s","type":"SCHEDULED","label":"Bắt đầu","position":{"x":1,"y":2},
                       "configuration":{"startAt":"2027-01-15T09:00:00+07:00"}},
                      {"id":"%s","type":"EMAIL","label":"Email","position":{"x":1,"y":2},
                       "configuration":{"connectorId":%s,"templateId":%s,"templateVersion":%s}},
                      {"id":"%s","type":"CHECK_INTERACTION","label":"Click","position":{"x":1,"y":2},
                       "configuration":{"eventType":"EMAIL_CLICKED"}}
                    ],
                    "edges": [
                      {"sourceNodeId":"%s","branchKey":"NEXT","targetNodeId":"%s","terminal":false},
                      {"sourceNodeId":"%s","branchKey":"NEXT","targetNodeId":"%s","terminal":false},
                      {"sourceNodeId":"%s","branchKey":"TRUE","targetNodeId":null,"terminal":true},
                      {"sourceNodeId":"%s","branchKey":"FALSE","targetNodeId":null,"terminal":true}
                    ]
                  }
                }
                """
                        .formatted(
                                segment,
                                starter,
                                send,
                                email.get("connector"),
                                email.get("template"),
                                email.get("version"),
                                check,
                                starter,
                                send,
                                send,
                                check,
                                check,
                                check);

        mvc.perform(
                        post("/api/v1/journey-graphs/validate")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(graph))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.issues").isEmpty())
                .andExpect(jsonPath("$.interactionSources." + check).value(send.toString()));
    }

    private void assertGraph(UUID journey, Kind kind, JourneyGraph expected) {
        var actual = graphs.findGraph(journey, kind).orElseThrow();
        assertThat(actual.metadata()).isEqualTo(expected.metadata());
        assertThat(actual.nodes()).containsExactlyInAnyOrderElementsOf(expected.nodes());
        assertThat(actual.edges()).containsExactlyInAnyOrderElementsOf(expected.edges());
    }
}
