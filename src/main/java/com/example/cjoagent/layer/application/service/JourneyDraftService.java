package com.example.cjoagent.layer.application.service;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.example.cjoagent.layer.application.exception.JourneyRequestException;
import com.example.cjoagent.layer.application.exception.JourneyRequestException.Kind;
import com.example.cjoagent.layer.application.port.outbound.JourneyGraphRepositoryPort;
import com.example.cjoagent.layer.application.port.outbound.JourneyRepositoryPort;
import com.example.cjoagent.layer.application.port.outbound.JourneyRepositoryPort.AuditAction;
import com.example.cjoagent.layer.application.port.outbound.JourneyRepositoryPort.PublicationFilter;
import com.example.cjoagent.layer.application.port.outbound.JourneyRepositoryPort.Sort;
import com.example.cjoagent.layer.application.validation.JourneyGraphValidator;
import com.example.cjoagent.layer.domain.model.Journey;
import com.example.cjoagent.layer.domain.model.JourneyGraph;
import com.example.cjoagent.layer.domain.model.JourneyGraph.Metadata;
import com.example.cjoagent.layer.domain.model.JourneyGraph.Node;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation.Issue;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation.Mode;
import com.example.cjoagent.layer.domain.model.JourneyNodeConfig.CheckInteraction;
import com.example.cjoagent.layer.domain.model.PageQuery;
import com.example.cjoagent.layer.domain.model.PageResult;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class JourneyDraftService {
    private final CampaignService campaigns;
    private final JourneyRepositoryPort journeys;
    private final JourneyGraphRepositoryPort graphs;
    private final JourneyGraphValidator validator;

    public record Creation(Journey journey, SaveResult saved) {}

    public record SaveResult(Journey.Draft draft, List<Issue> issues) {}

    /** Trả trang Journey thuộc đúng Campaign và bộ lọc yêu cầu. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<Journey> listByCampaign(
            UUID campaignId, PageQuery page, Sort sort, PublicationFilter filter) {
        campaigns.get(campaignId);
        return journeys.listByCampaign(campaignId, page, sort, filter);
    }

    /** Đọc metadata Journey độc lập với graph. */
    public Journey get(UUID id) {
        return journeys.find(id).orElseThrow(JourneyDraftService::missingJourney);
    }

    /** Tìm Journey theo tên trên toàn bộ Campaign. */
    public PageResult<Journey> search(PageQuery page) {
        return journeys.search(page);
    }

    /** Tạo Journey và Campaign mới nếu cần, rồi ghi bản nháp và audit cùng giao dịch. */
    @Transactional
    public Creation createFromWizard(
            UUID id,
            UUID campaignId,
            String newCampaignName,
            String rawName,
            JourneyGraph graph,
            String requestId) {
        var name = CampaignService.normalizeName(rawName, "name", "Journey");
        var issues = validateDraft(graph);
        var campaign =
                campaignId != null
                        ? campaigns.get(campaignId)
                        : campaigns.create(
                                CampaignService.normalizeName(
                                        newCampaignName, "newCampaign.name", "Campaign"));
        try {
            journeys.insert(id, campaign.id(), name);
        } catch (DuplicateKeyException ex) {
            throw new JourneyRequestException(
                    Kind.CONFLICT,
                    "JOURNEY_ID_EXISTS",
                    "Journey đã được tạo. Mở lại bằng ID hiện tại để kiểm tra.",
                    Map.of("journeyId", id));
        }
        var prepared = draftGraph(graph);
        var state = writeDraft(id, prepared, AuditAction.DRAFT_CREATED, requestId);
        return new Creation(state, new SaveResult(asDraft(state, prepared), issues));
    }

    /** Đọc revision và graph bản nháp trong cùng ảnh chụp MySQL. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Journey.Draft getDraft(UUID id) {
        var state = journeys.find(id).orElseThrow(JourneyDraftService::missingJourney);
        var graph =
                graphs.findGraph(id, JourneyGraph.Kind.DRAFT)
                        .orElseThrow(JourneyDraftService::missingDraft);
        return asDraft(state, graph);
    }

    /** So khớp revision dưới khóa ghi trước khi thay graph và ghi audit. */
    @Transactional
    public SaveResult saveDraft(UUID id, long revision, JourneyGraph graph, String requestId) {
        var state = journeys.lock(id).orElseThrow(JourneyDraftService::missingJourney);
        if (state.draftRevision() != revision) {
            throw new JourneyRequestException(
                    Kind.CONFLICT,
                    "DRAFT_REVISION_CONFLICT",
                    "Bản nháp đã thay đổi. Tải bản mới để đối chiếu.",
                    Map.of("currentRevision", state.draftRevision()));
        }
        if (!state.hasDraft()) {
            throw missingDraft();
        }

        var issues = validateDraft(graph);
        var prepared = draftGraph(graph);
        var saved = writeDraft(id, prepared, AuditAction.DRAFT_SAVED, requestId);
        return new SaveResult(asDraft(saved, prepared), issues);
    }

    /**
     * Dùng lại bản nháp đang có hoặc tạo một bản nháp từ graph đã phát hành. Giữ nguyên revision vì nội
     * dung chưa đổi và lần phát hành trước đã đổi số, nên bản nháp cũ không thể ghi đè.
     */
    @Transactional
    public Journey.Draft openDraft(UUID id, String requestId) {
        var state = journeys.lock(id).orElseThrow(JourneyDraftService::missingJourney);
        var existing = graphs.findGraph(id, JourneyGraph.Kind.DRAFT);
        if (existing.isPresent()) {
            return asDraft(state, existing.get());
        }

        if (!state.hasPublished()) {
            throw missingDraft();
        }
        var published =
                graphs.findGraph(id, JourneyGraph.Kind.PUBLISHED)
                        .orElseThrow(JourneyDraftService::missingDraft);
        var graph = draftGraph(published);
        graphs.replaceGraph(id, JourneyGraph.Kind.DRAFT, graph);
        journeys.appendDraftAudit(id, state.draftRevision(), AuditAction.DRAFT_OPENED, requestId);
        return asDraft(state, graph);
    }

    private Journey writeDraft(UUID id, JourneyGraph graph, AuditAction action, String requestId) {
        graphs.replaceGraph(id, JourneyGraph.Kind.DRAFT, graph);
        var saved = journeys.advanceDraftRevision(id);
        journeys.appendDraftAudit(id, saved.draftRevision(), action, requestId);
        return saved;
    }

    private List<Issue> validateDraft(JourneyGraph graph) {
        var result = validator.validate(graph, Mode.DRAFT);
        if (!result.valid()) {
            throw new JourneyRequestException(
                    Kind.UNPROCESSABLE,
                    "JOURNEY_GRAPH_INVALID",
                    "Cần sửa lỗi cấu trúc hoặc dữ liệu trước khi lưu bản nháp.",
                    Map.of("issues", result.issues()));
        }
        return result.issues();
    }

    private static JourneyGraph draftGraph(JourneyGraph graph) {
        var ids = graph.metadata().segmentIds();
        var metadata =
                new Metadata(
                        graph.metadata().timeZone(),
                        ids == null ? List.of() : ids.stream().distinct().toList(),
                        Map.of());
        var nodes =
                graph.nodes().stream()
                        .map(
                                node -> {
                                    if (node.configuration() instanceof CheckInteraction check
                                            && check.sourceSendNodeId() != null) {
                                        return new Node(
                                                node.id(),
                                                node.type(),
                                                node.label(),
                                                node.position(),
                                                new CheckInteraction(
                                                        check.eventType(),
                                                        check.sendStatus(),
                                                        null));
                                    }
                                    return node;
                                })
                        .toList();
        return new JourneyGraph(metadata, nodes, graph.edges());
    }

    private static Journey.Draft asDraft(Journey state, JourneyGraph graph) {
        return new Journey.Draft(state.id(), state.draftRevision(), graph, state.updatedAt());
    }

    private static JourneyRequestException missingJourney() {
        return JourneyRequestException.missing("JOURNEY_NOT_FOUND", "Không tìm thấy Journey.");
    }

    private static JourneyRequestException missingDraft() {
        return JourneyRequestException.missing(
                "JOURNEY_DRAFT_NOT_FOUND", "Journey chưa có bản nháp.");
    }
}
