package com.example.cjoagent.layer.application.agent.tool;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import com.example.cjoagent.layer.application.agent.tool.AgentToolRegistry.Parameter;
import com.example.cjoagent.layer.application.agent.tool.AgentToolRegistry.Tool;
import com.example.cjoagent.layer.application.service.JourneyDraftService;
import com.example.cjoagent.layer.application.service.JourneyGraphJsonReader;
import com.example.cjoagent.layer.application.service.JourneyGraphValidator;
import com.example.cjoagent.layer.application.service.JourneyPublicationService;
import com.example.cjoagent.layer.domain.model.Journey;
import com.example.cjoagent.layer.domain.model.JourneyGraph;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation.Mode;
import com.example.cjoagent.layer.domain.model.PageQuery;
import com.fasterxml.jackson.databind.JsonNode;

@Component
public class JourneyTools {
    private static final String CONTRACT_VERSION = "1";
    private static final Parameter GRAPH =
            new Parameter(
                    true,
                    Map.of(
                            "type",
                            "object",
                            "description",
                            "Graph phẳng theo get_journey_contract.",
                            "properties",
                            Map.of(
                                    "timeZone",
                                    Map.of("type", "string"),
                                    "segmentIds",
                                    Map.of("type", "array", "items", Map.of("type", "integer")),
                                    "nodes",
                                    Map.of("type", "array", "items", Map.of("type", "object")),
                                    "edges",
                                    Map.of("type", "array", "items", Map.of("type", "object"))),
                            "required",
                            List.of("nodes", "edges"),
                            "additionalProperties",
                            false),
                    JsonNode::isObject);
    private final JourneyDraftService drafts;
    private final JourneyPublicationService publication;
    private final JourneyGraphValidator validator;
    private final JourneyGraphJsonReader reader;
    private final String contract;

    public JourneyTools(
            JourneyDraftService drafts,
            JourneyPublicationService publication,
            JourneyGraphValidator validator,
            JourneyGraphJsonReader reader)
            throws IOException {
        this.drafts = drafts;
        this.publication = publication;
        this.validator = validator;
        this.reader = reader;
        this.contract =
                new ClassPathResource("agent/journey-contract.md")
                        .getContentAsString(StandardCharsets.UTF_8);
    }

    /** Công bố hợp đồng và các thao tác đọc, kiểm tra Journey. */
    List<Tool> definitions() {
        return List.of(
                new Tool(
                        "get_journey_contract",
                        "Đọc hợp đồng hiện hành trước khi tạo hoặc sửa graph.",
                        Map.of(),
                        input -> Map.of("contractVersion", CONTRACT_VERSION, "contract", contract)),
                new Tool(
                        "search_journeys",
                        "Tìm Journey theo tên trên toàn bộ Campaign.",
                        CatalogTools.SEARCH,
                        this::searchJourneys),
                new Tool(
                        "get_journey",
                        "Đọc metadata và graph theo ID. Chỉ định loại graph cần đọc.",
                        Map.of(
                                "id",
                                Parameter.uuid("ID Journey.", true),
                                "kind",
                                Parameter.choice(
                                        "Bản nháp hoặc cấu hình phát hành.",
                                        true,
                                        "DRAFT",
                                        "PUBLISHED")),
                        this::getJourney),
                new Tool(
                        "validate_journey",
                        "Kiểm tra graph theo chế độ lưu bản nháp hoặc phát hành.",
                        Map.of(
                                "graph",
                                GRAPH,
                                "mode",
                                Parameter.choice("Chế độ kiểm tra.", true, "DRAFT", "PUBLISH")),
                        input ->
                                validator.validate(
                                        reader.readGraph(input.get("graph")),
                                        Mode.valueOf(input.get("mode").asText()))),
                new Tool(
                        "preview_journey",
                        "Xem lỗi graph và số hồ sơ khớp Segment của graph chưa lưu.",
                        Map.of("graph", GRAPH),
                        this::previewJourney));
    }

    private Object searchJourneys(JsonNode input) {
        return drafts.search(
                new PageQuery(
                        input.path("query").asText("").strip(),
                        input.path("page").asInt(1),
                        input.path("limit").asInt(10),
                        PageQuery.Direction.DESC));
    }

    private Object getJourney(JsonNode input) {
        var id = UUID.fromString(input.get("id").asText());
        var kind = JourneyGraph.Kind.valueOf(input.get("kind").asText());
        var journey = drafts.get(id);
        if (kind == JourneyGraph.Kind.DRAFT) {
            var draft = drafts.getDraft(id);
            return new JourneyDetails(journey, kind, draft.revision(), null, flat(draft.graph()));
        }
        var published = publication.published(id);
        return new JourneyDetails(
                journey, kind, null, published.publicationId(), flat(published.graph()));
    }

    private Object previewJourney(JsonNode input) {
        var graph = reader.readGraph(input.get("graph"));
        var validation = validator.validate(graph, Mode.DRAFT);
        var segments = graph.metadata().segmentIds();
        Long total =
                validation.valid() && segments != null && !segments.isEmpty()
                        ? publication.previewAudienceTotal(graph)
                        : null;
        return new Preview(validation, total);
    }

    private GraphView flat(JourneyGraph graph) {
        return new GraphView(
                graph.metadata().timeZone(),
                graph.metadata().segmentIds(),
                graph.nodes(),
                graph.edges());
    }

    private record GraphView(
            String timeZone,
            List<Long> segmentIds,
            List<JourneyGraph.Node> nodes,
            List<JourneyGraph.Edge> edges) {}

    private record JourneyDetails(
            Journey journey,
            JourneyGraph.Kind kind,
            Long revision,
            UUID publicationId,
            GraphView graph) {}

    private record Preview(JourneyGraphValidation validation, Long matchedProfiles) {}
}
