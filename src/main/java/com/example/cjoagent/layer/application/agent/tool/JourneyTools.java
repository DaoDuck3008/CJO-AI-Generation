package com.example.cjoagent.layer.application.agent.tool;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import com.example.cjoagent.layer.application.agent.tool.AgentToolRegistry.Parameter;
import com.example.cjoagent.layer.application.agent.tool.AgentToolRegistry.Tool;
import com.example.cjoagent.layer.application.exception.JourneyRequestException;
import com.example.cjoagent.layer.application.service.JourneyDraftService;
import com.example.cjoagent.layer.application.service.JourneyPublicationService;
import com.example.cjoagent.layer.application.support.JourneyGraphJsonReader;
import com.example.cjoagent.layer.application.validation.JourneyGraphValidator;
import com.example.cjoagent.layer.domain.model.AgentTurn;
import com.example.cjoagent.layer.domain.model.Journey;
import com.example.cjoagent.layer.domain.model.JourneyGraph;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation.Mode;
import com.example.cjoagent.layer.domain.model.PageQuery;
import com.fasterxml.jackson.databind.JsonNode;

@Component
public class JourneyTools {
    private static final String CONTRACT_VERSION = "1";
    static final Parameter GRAPH =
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
    private final String frontendUrl;

    public JourneyTools(
            JourneyDraftService drafts,
            JourneyPublicationService publication,
            JourneyGraphValidator validator,
            JourneyGraphJsonReader reader,
            @Value("${cjo.frontend-url}") String frontendUrl)
            throws IOException {
        this.frontendUrl = frontendUrl.replaceAll("/+$", "");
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
                        this::previewJourney),
                new Tool(
                        "check_publish_readiness",
                        "Kiểm tra bản nháp đã lưu của một Journey có phát hành được lúc này"
                                + " không, kèm lý do. Không phát hành.",
                        Map.of("journeyId", Parameter.uuid("ID Journey.", true)),
                        this::checkReadiness),
                new Tool(
                        "open_journey_draft",
                        "Mở bản nháp để sửa Journey đã phát hành, cấu hình đang chạy giữ nguyên."
                                + " Chỉ gọi sau khi người dùng đồng ý.",
                        Map.of("journeyId", Parameter.uuid("ID Journey.", true)),
                        input -> {
                            throw new IllegalStateException("Cần ngữ cảnh lượt chat.");
                        }));
    }

    /** Mở hoặc dùng lại bản nháp, audit theo request của lượt chat. */
    Object openDraft(JsonNode input, AgentTurn.Claim claim) {
        if (claim == null) {
            throw JourneyRequestException.invalid("context", "Cần lượt chat để mở bản nháp.");
        }
        var id = UUID.fromString(input.get("journeyId").asText());
        var draft = drafts.openDraft(id, claim.turn().requestId().toString());
        return new OpenedDraft(id, draft.revision(), journeyUrl(id));
    }

    private Object checkReadiness(JsonNode input) {
        var id = UUID.fromString(input.get("journeyId").asText());
        var result = publication.readiness(id);
        return new ReadinessView(
                result.blockers().isEmpty(),
                result.blockers(),
                result.issues().stream().limit(10).toList(),
                result.matchedProfiles(),
                journeyUrl(id));
    }

    private String journeyUrl(UUID id) {
        return frontendUrl + "/journeys/" + id;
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

    private record OpenedDraft(UUID journeyId, long revision, String journeyUrl) {}

    private record ReadinessView(
            boolean ready,
            List<String> blockers,
            List<JourneyPublicationService.Issue> issues,
            Long matchedProfiles,
            String journeyUrl) {}

    private record Preview(JourneyGraphValidation validation, Long matchedProfiles) {}
}
