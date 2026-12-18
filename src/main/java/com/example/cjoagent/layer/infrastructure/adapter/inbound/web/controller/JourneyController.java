package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.MDC;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.cjoagent.layer.application.service.JourneyDraftService;
import com.example.cjoagent.layer.application.service.JourneyRequestException;
import com.example.cjoagent.layer.domain.enum_constant.ActivationNodeType;
import com.example.cjoagent.layer.domain.model.Journey;
import com.example.cjoagent.layer.domain.model.JourneyGraph.Edge;
import com.example.cjoagent.layer.domain.model.JourneyGraph.Position;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation.Issue;
import com.fasterxml.jackson.databind.JsonNode;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/journeys")
@RequiredArgsConstructor
public class JourneyController {
    private final JourneyDraftService journeys;
    private final JourneyGraphRequestReader reader;

    /** Tạo Journey từ wizard, có thể tạo Campaign trong cùng giao dịch. */
    @PostMapping
    public ResponseEntity<CreatedJourney> create(@RequestBody JsonNode body) {
        var input = reader.read(body, CreateJourneyRequest.class, "");
        if (input == null || input.id() == null) {
            throw reader.invalidJson("id", null);
        }
        if ((input.campaignId() == null) == (input.newCampaign() == null)) {
            throw JourneyRequestException.invalid(
                    "campaignId", "Chọn Campaign hiện có hoặc tạo một Campaign mới.");
        }
        var created =
                journeys.createFromWizard(
                        input.id(),
                        input.campaignId(),
                        input.newCampaign() == null ? null : input.newCampaign().name(),
                        input.name(),
                        reader.readGraph(input.graph()),
                        MDC.get("requestId"));
        return ResponseEntity.created(URI.create("/api/v1/journeys/" + created.journey().id()))
                .body(
                        new CreatedJourney(
                                created.journey(),
                                toView(created.saved().draft(), created.saved().issues()),
                                created.saved().issues()));
    }

    /** Đọc metadata Journey để hiển thị trang chi tiết. */
    @GetMapping("/{id}")
    public Journey get(@PathVariable UUID id) {
        return journeys.get(id);
    }

    /** Đọc graph bản nháp và revision hiện hành. */
    @GetMapping("/{id}/draft")
    public DraftView getDraft(@PathVariable UUID id) {
        return toView(journeys.getDraft(id), List.of());
    }

    /** Mở bản nháp đang có hoặc sao chép cấu hình đã phát hành. */
    @PostMapping("/{id}/draft/open")
    public DraftView openDraft(@PathVariable UUID id) {
        return toView(journeys.openDraft(id, MDC.get("requestId")), List.of());
    }

    /** Lưu graph nếu revision gửi lên vẫn khớp. */
    @PutMapping("/{id}/draft")
    public DraftView saveDraft(@PathVariable UUID id, @RequestBody JsonNode body) {
        var input = reader.read(body, SaveDraftRequest.class, "");
        if (input == null || input.revision() == null) {
            throw reader.invalidJson("revision", null);
        }
        if (input.revision() < 0) {
            throw JourneyRequestException.invalid("revision", "Revision phải là số không âm.");
        }
        var saved =
                journeys.saveDraft(
                        id,
                        input.revision(),
                        reader.readGraph(input.graph()),
                        MDC.get("requestId"));
        return toView(saved.draft(), saved.issues());
    }

    private static DraftView toView(Journey.Draft draft, List<Issue> issues) {
        var graph = draft.graph();
        var metadata = graph.metadata();
        var segmentIds = metadata.segmentIds() == null ? List.<Long>of() : metadata.segmentIds();
        return new DraftView(
                draft.journeyId(),
                draft.revision(),
                new GraphView(
                        metadata.timeZone(),
                        segmentIds,
                        graph.nodes().stream()
                                .map(
                                        node ->
                                                new NodeView(
                                                        node.id(),
                                                        node.type(),
                                                        node.label() == null ? "" : node.label(),
                                                        node.position(),
                                                        node.configuration() == null
                                                                ? Map.of()
                                                                : node.configuration()))
                                .toList(),
                        graph.edges()),
                draft.updatedAt(),
                issues);
    }

    public record CreatedJourney(Journey journey, DraftView draft, List<Issue> issues) {}

    public record DraftView(
            UUID journeyId,
            long revision,
            GraphView graph,
            Instant updatedAt,
            List<Issue> issues) {}

    public record GraphView(
            String timeZone, List<Long> segmentIds, List<NodeView> nodes, List<Edge> edges) {}

    public record NodeView(
            UUID id,
            ActivationNodeType type,
            String label,
            Position position,
            Object configuration) {}

    private record CreateJourneyRequest(
            UUID id,
            UUID campaignId,
            CampaignController.CampaignInput newCampaign,
            String name,
            JsonNode graph) {}

    private record SaveDraftRequest(Long revision, JsonNode graph) {}
}
