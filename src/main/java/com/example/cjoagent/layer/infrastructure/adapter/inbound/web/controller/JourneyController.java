package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller;

import java.net.URI;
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

import com.example.cjoagent.layer.application.exception.JourneyRequestException;
import com.example.cjoagent.layer.application.service.JourneyDraftService;
import com.example.cjoagent.layer.domain.model.Journey;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation.Issue;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request.CreateJourneyRequest;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request.SaveDraftRequest;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.response.CreatedJourneyResponse;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.response.JourneyDraftResponse;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.response.JourneyGraphResponse;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.response.JourneyNodeResponse;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.support.JourneyGraphRequestReader;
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
    public ResponseEntity<CreatedJourneyResponse> create(@RequestBody JsonNode body) {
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
                        new CreatedJourneyResponse(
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
    public JourneyDraftResponse getDraft(@PathVariable UUID id) {
        return toView(journeys.getDraft(id), List.of());
    }

    /** Mở bản nháp đang có hoặc sao chép cấu hình đã phát hành. */
    @PostMapping("/{id}/draft/open")
    public JourneyDraftResponse openDraft(@PathVariable UUID id) {
        return toView(journeys.openDraft(id, MDC.get("requestId")), List.of());
    }

    /** Lưu graph nếu revision gửi lên vẫn khớp. */
    @PutMapping("/{id}/draft")
    public JourneyDraftResponse saveDraft(@PathVariable UUID id, @RequestBody JsonNode body) {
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

    private static JourneyDraftResponse toView(Journey.Draft draft, List<Issue> issues) {
        var graph = draft.graph();
        var metadata = graph.metadata();
        var segmentIds = metadata.segmentIds() == null ? List.<Long>of() : metadata.segmentIds();
        return new JourneyDraftResponse(
                draft.journeyId(),
                draft.revision(),
                new JourneyGraphResponse(
                        metadata.timeZone(),
                        segmentIds,
                        graph.nodes().stream()
                                .map(
                                        node ->
                                                new JourneyNodeResponse(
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
}
