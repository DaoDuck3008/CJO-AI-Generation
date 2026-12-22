package com.example.cjoagent.layer.application.agent;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.cjoagent.layer.application.port.outbound.AgentProposalRepositoryPort;
import com.example.cjoagent.layer.application.port.outbound.AgentRepositoryPort;
import com.example.cjoagent.layer.application.port.outbound.AgentTurnRepositoryPort;
import com.example.cjoagent.layer.application.service.CampaignService;
import com.example.cjoagent.layer.application.service.JourneyDraftService;
import com.example.cjoagent.layer.application.service.JourneyGraphJsonReader;
import com.example.cjoagent.layer.application.service.JourneyGraphValidator;
import com.example.cjoagent.layer.application.service.JourneyRequestException;
import com.example.cjoagent.layer.domain.model.AgentProposal;
import com.example.cjoagent.layer.domain.model.AgentTurn;
import com.example.cjoagent.layer.domain.model.JourneyGraph;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation.Mode;
import com.example.cjoagent.layer.domain.model.PageQuery;
import com.example.cjoagent.layer.domain.model.PageResult;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AgentProposalService {
    private final AgentProposalRepositoryPort proposals;
    private final AgentRepositoryPort conversations;
    private final AgentTurnRepositoryPort turns;
    private final CampaignService campaigns;
    private final JourneyDraftService drafts;
    private final JourneyGraphJsonReader reader;
    private final JourneyGraphValidator validator;
    private final ObjectMapper json;

    public record ProposalView(AgentProposal proposal, JourneyGraphValidation validation) {}

    public record Diff(
            Object before,
            JsonNode after,
            List<Change> nodes,
            List<Change> edges,
            boolean metadataChanged,
            boolean stale) {}

    public record Change(String key, Object before, Object after) {}

    public record Applied(UUID journeyId, Long revision) {}

    public record ProposalPage(List<AgentProposal.Summary> items, Long nextOffset) {}

    public record Overview(
            PageResult<AgentProposal.Entry> page, Map<AgentProposal.Status, Long> counts) {}

    /** Tìm đề xuất của mọi hội thoại cùng số lượng theo trạng thái. */
    @Transactional(readOnly = true)
    public Overview search(PageQuery page, AgentProposal.Filter filter) {
        return new Overview(
                proposals.search(page, filter), proposals.countByStatus(page.text(), filter));
    }

    /** Từ chối đề xuất đang chờ. Gọi lại với đề xuất đã từ chối không gây lỗi. */
    @Transactional
    public void reject(UUID id) {
        var proposal = proposals.lockProposal(id).orElseThrow(AgentProposalService::missing);
        if (proposal.status() == AgentProposal.Status.REJECTED) {
            return;
        }
        if (!proposals.markProposalRejected(id)) {
            throw new JourneyRequestException(
                    JourneyRequestException.Kind.CONFLICT,
                    "PROPOSAL_NOT_PENDING",
                    "Đề xuất đã được áp dụng nên không thể từ chối.",
                    Map.of());
        }
    }

    /** Trả danh sách đề xuất để frontend phục hồi card khi mở lại chat. */
    public ProposalPage list(UUID conversationId, int offset, int limit) {
        var rows = proposals.listByConversation(conversationId, offset, limit + 1);
        return new ProposalPage(
                rows.stream().limit(limit).toList(),
                rows.size() > limit ? (long) offset + limit : null);
    }

    /** Lưu proposal gắn với lượt/tool, đảm bảo worker hết quyền không tạo bản trùng. */
    @Transactional
    public ProposalView propose(JsonNode input, AgentTurn.Claim claim, String callId) {
        if (claim == null || callId == null || callId.isBlank()) {
            throw JourneyRequestException.invalid("context", "Cần lượt chat để tạo đề xuất.");
        }
        requireClaim(claim);

        // tìm xem proposal đó đã tồn tại trong DB chưa
        var existing =
                proposals.findByOrigin(
                        claim.turn().conversationId(), claim.turn().requestId(), callId);

        // Có thì trả luôn
        if (existing.isPresent()) {
            return view(existing.get());
        }

        // không có thì validator trước, đủ điều kiện thì mới cho qua
        var kind = AgentProposal.Kind.valueOf(input.path("kind").asText());
        var graph = reader.readGraph(input.path("graph"));
        var validation = validator.validate(graph, Mode.DRAFT);
        if (!validation.valid()) {
            throw new JourneyRequestException(
                    JourneyRequestException.Kind.UNPROCESSABLE,
                    "JOURNEY_GRAPH_INVALID",
                    "Graph có lỗi, hãy sửa theo issues.",
                    Map.of("issues", validation.issues()));
        }

        UUID campaign;
        UUID journey = null;
        Long revision = null;
        String name = null;
        Object before = null;

        // Nếu như kiểu của proposal là tạo mới CREATE và không có Ca
        if (kind == AgentProposal.Kind.CREATE) {
            if (!input.hasNonNull("campaignId")
                    || !input.hasNonNull("name")
                    || input.path("name").asText().isBlank()
                    || input.has("journeyId")
                    || input.has("baseRevision")) {
                throw JourneyRequestException.invalid(
                        "kind", "CREATE cần campaignId, name và graph.");
            }
            campaign = UUID.fromString(input.path("campaignId").asText());
            campaigns.get(campaign);
            name = input.path("name").asText().strip();
        } else {
            // Nếu như kind là UPDATE
            if (!input.hasNonNull("journeyId")
                    || !input.hasNonNull("baseRevision")
                    || input.has("campaignId")
                    || input.has("name")) {
                throw JourneyRequestException.invalid(
                        "kind", "UPDATE cần journeyId, baseRevision và graph.");
            }
            journey = UUID.fromString(input.path("journeyId").asText());
            revision = input.path("baseRevision").longValue();
            var state = drafts.get(journey);
            var draft = drafts.getDraft(journey);
            // Nếu revision của draft thật khác với revision của AI trả ra thì throw conflict
            if (draft.revision() != revision) {
                throw conflict(draft.revision());
            }
            campaign = state.campaignId();
            before = flat(draft.graph());
        }
        var payload = json.createObjectNode();
        payload.put("contractVersion", "1");
        if (name != null) payload.put("name", name);
        payload.set("graph", input.get("graph"));
        if (before != null) payload.set("baseGraph", json.valueToTree(before));
        payload.set("issues", json.valueToTree(validation.issues()));

        // Lưu CSDL
        var proposal =
                proposals.createProposal(
                        new AgentProposal.Draft(
                                claim.turn().conversationId(),
                                journey,
                                campaign,
                                revision,
                                kind,
                                payload),
                        claim.turn().requestId(),
                        callId);
        return new ProposalView(proposal, validation);
    }

    /** Trả graph đề xuất cùng lỗi kiểm tra hiện hành. */
    public ProposalView get(UUID id) {
        return view(proposals.findProposal(id).orElseThrow(AgentProposalService::missing));
    }

    private ProposalView view(AgentProposal proposal) {
        var graph = reader.readGraph(proposal.payload().get("graph"));
        return new ProposalView(proposal, validator.validate(graph, Mode.DRAFT));
    }

    /**
     * Lưu graph người dùng chỉnh tay. Snapshot gốc và revision bản nháp giữ nguyên để trang so
     * sánh vẫn đúng.
     */
    @Transactional
    public ProposalView update(UUID id, long revision, JsonNode input) {
        var proposal = proposals.lockProposal(id).orElseThrow(AgentProposalService::missing);
        requirePending(proposal);
        requireRevision(proposal, revision);
        if (proposal.kind() == AgentProposal.Kind.UPDATE) {
            long current = drafts.get(proposal.journeyId()).draftRevision();
            if (current != proposal.baseRevision()) {
                throw conflict(current);
            }
        }
        var validation = validator.validate(reader.readGraph(input), Mode.DRAFT);
        if (!validation.valid()) {
            throw new JourneyRequestException(
                    JourneyRequestException.Kind.UNPROCESSABLE,
                    "JOURNEY_GRAPH_INVALID",
                    "Sơ đồ còn lỗi nên chưa lưu được.",
                    Map.of("issues", validation.issues()));
        }
        ObjectNode payload = proposal.payload().deepCopy();
        payload.set("graph", input);
        payload.set("issues", json.valueToTree(validation.issues()));
        if (!proposals.updateProposalPayload(id, revision, payload)) {
            throw new IllegalStateException("Không thể cập nhật đề xuất.");
        }
        return new ProposalView(proposals.findProposal(id).orElseThrow(), validation);
    }

    /** Đọc đề xuất cho trợ lý, chỉ trong hội thoại đã tạo ra nó. */
    public ProposalView readForAgent(UUID id, AgentTurn.Claim claim) {
        var proposal = proposals.findProposal(id).orElseThrow(AgentProposalService::missing);
        requireConversation(proposal, claim);
        return view(proposal);
    }

    /** Trợ lý sửa đề xuất đã có. Gọi lại với đúng graph đang lưu thì không tăng phiên bản. */
    @Transactional
    public ProposalView revise(UUID id, long revision, JsonNode graph, AgentTurn.Claim claim) {
        requireClaim(claim);
        var proposal = proposals.lockProposal(id).orElseThrow(AgentProposalService::missing);
        requireConversation(proposal, claim);
        if (proposal.status() == AgentProposal.Status.PENDING
                && canonical(proposal.payload().get("graph")).equals(canonical(graph))) {
            return view(proposal);
        }
        return update(id, revision, graph);
    }

    /** Bản nháp đã đổi sau khi tạo đề xuất sửa. */
    public boolean stale(AgentProposal proposal) {
        return proposal.kind() == AgentProposal.Kind.UPDATE
                && drafts.get(proposal.journeyId()).draftRevision() != proposal.baseRevision();
    }

    private JsonNode canonical(JsonNode graph) {
        return json.valueToTree(flat(reader.readGraph(graph)));
    }

    private void requireClaim(AgentTurn.Claim claim) {
        if (claim == null
                || !conversations.lockConversation(claim.turn().conversationId())
                || !turns.renew(claim)) {
            throw new JourneyRequestException(
                    JourneyRequestException.Kind.CONFLICT,
                    "AGENT_TURN_EXPIRED",
                    "Lượt chat đã hết quyền xử lý.",
                    Map.of());
        }
    }

    private static void requireConversation(AgentProposal proposal, AgentTurn.Claim claim) {
        if (claim == null || !claim.turn().conversationId().equals(proposal.conversationId())) {
            throw missing();
        }
    }

    /** So sánh với snapshot gốc đã lưu, kể cả khi bản nháp hiện hành đã thay đổi. */
    public Diff diff(UUID id) {
        var proposal = proposals.findProposal(id).orElseThrow(AgentProposalService::missing);
        var baseGraph = proposal.payload().get("baseGraph");
        // Dùng cùng kiểu dữ liệu và giá trị mặc định cho snapshot và graph AI gửi.
        JsonNode before =
                baseGraph == null ? null : json.valueToTree(flat(reader.readGraph(baseGraph)));
        JsonNode after = json.valueToTree(flat(reader.readGraph(proposal.payload().get("graph"))));
        boolean stale = stale(proposal);
        boolean metadata =
                before == null
                        || !Objects.equals(before.get("timeZone"), after.get("timeZone"))
                        || !Objects.equals(before.get("segmentIds"), after.get("segmentIds"));
        return new Diff(
                before,
                after,
                changes(before, after, "nodes", node -> node.path("id").asText()),
                changes(
                        before,
                        after,
                        "edges",
                        edge ->
                                edge.path("sourceNodeId").asText()
                                        + "/"
                                        + edge.path("branchKey").asText()),
                metadata,
                stale);
    }

    /** Áp dụng proposal và ghi trạng thái cùng transaction với graph và audit. */
    @Transactional
    public Applied apply(UUID id, long expected, String requestId) {
        var proposal = proposals.lockProposal(id).orElseThrow(AgentProposalService::missing);
        if (proposal.status() == AgentProposal.Status.APPLIED) {
            return new Applied(proposal.appliedJourneyId(), proposal.appliedRevision());
        }
        requirePending(proposal);
        // Người dùng chỉ áp dụng đúng nội dung đã xem.
        requireRevision(proposal, expected);
        var graph = reader.readGraph(proposal.payload().get("graph"));
        UUID journeyId;
        long revision;
        if (proposal.kind() == AgentProposal.Kind.CREATE) {
            journeyId = UUID.randomUUID();
            var created =
                    drafts.createFromWizard(
                            journeyId,
                            proposal.campaignId(),
                            null,
                            proposal.payload().path("name").asText(),
                            graph,
                            requestId);
            revision = created.saved().draft().revision();
        } else {
            journeyId = proposal.journeyId();
            revision =
                    drafts.saveDraft(journeyId, proposal.baseRevision(), graph, requestId)
                            .draft()
                            .revision();
        }
        if (!proposals.markProposalApplied(id, journeyId, revision)) {
            throw new IllegalStateException("Không thể cập nhật trạng thái đề xuất.");
        }
        return new Applied(journeyId, revision);
    }

    private List<Change> changes(
            JsonNode before, JsonNode after, String field, Function<JsonNode, String> key) {
        var old = index(before == null ? null : before.get(field), key);
        var updated = index(after.get(field), key);
        var keys = new java.util.LinkedHashSet<>(old.keySet());
        keys.addAll(updated.keySet());
        var changes = new ArrayList<Change>();
        for (String item : keys) {
            if (!Objects.equals(old.get(item), updated.get(item))) {
                changes.add(new Change(item, old.get(item), updated.get(item)));
            }
        }
        return changes;
    }

    private Map<String, JsonNode> index(JsonNode nodes, Function<JsonNode, String> key) {
        var result = new LinkedHashMap<String, JsonNode>();
        if (nodes != null && nodes.isArray()) {
            nodes.forEach(node -> result.put(key.apply(node), node));
        }
        return result;
    }

    private Map<String, Object> flat(JourneyGraph graph) {
        return Map.of(
                "timeZone",
                graph.metadata().timeZone(),
                "segmentIds",
                graph.metadata().segmentIds() == null ? List.of() : graph.metadata().segmentIds(),
                "nodes",
                graph.nodes(),
                "edges",
                graph.edges());
    }

    private static void requirePending(AgentProposal proposal) {
        if (proposal.status() != AgentProposal.Status.PENDING) {
            throw new JourneyRequestException(
                    JourneyRequestException.Kind.CONFLICT,
                    "PROPOSAL_NOT_PENDING",
                    "Đề xuất không còn chờ áp dụng.",
                    Map.of());
        }
    }

    private static void requireRevision(AgentProposal proposal, long revision) {
        if (proposal.revision() != revision) {
            throw new JourneyRequestException(
                    JourneyRequestException.Kind.CONFLICT,
                    "PROPOSAL_REVISION_CONFLICT",
                    "Đề xuất đã được sửa ở nơi khác. Tải bản mới để đối chiếu.",
                    Map.of("currentRevision", proposal.revision()));
        }
    }

    private JourneyRequestException conflict(long revision) {
        return new JourneyRequestException(
                JourneyRequestException.Kind.CONFLICT,
                "DRAFT_REVISION_CONFLICT",
                "Bản nháp đã thay đổi.",
                Map.of("currentRevision", revision));
    }

    private static JourneyRequestException missing() {
        return JourneyRequestException.missing("PROPOSAL_NOT_FOUND", "Không tìm thấy đề xuất.");
    }
}
