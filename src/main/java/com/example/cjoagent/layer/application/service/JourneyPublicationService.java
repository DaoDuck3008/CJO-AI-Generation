package com.example.cjoagent.layer.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.example.cjoagent.layer.application.exception.JourneyRequestException;
import com.example.cjoagent.layer.application.port.outbound.JourneyGraphRepositoryPort;
import com.example.cjoagent.layer.application.port.outbound.JourneyRepositoryPort;
import com.example.cjoagent.layer.application.port.outbound.JourneyRuntimeRepositoryPort;
import com.example.cjoagent.layer.application.port.outbound.ProfileIndexPort;
import com.example.cjoagent.layer.application.validation.JourneyGraphValidator;
import com.example.cjoagent.layer.application.validation.ProfileConditionValidator;
import com.example.cjoagent.layer.domain.model.CdpField;
import com.example.cjoagent.layer.domain.model.Journey;
import com.example.cjoagent.layer.domain.model.JourneyGraph;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation;
import com.example.cjoagent.layer.domain.model.JourneyNodeConfig;
import com.example.cjoagent.layer.domain.model.SegmentFilter;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class JourneyPublicationService {
    private static final String STOP_FIRST = "Dừng Journey trước khi phát hành lại.";
    private static final String STILL_RUNNING = "Journey còn khách đang chạy.";
    private static final String EMPTY_AUDIENCE = "Không có hồ sơ khớp với đối tượng đã chọn.";
    private static final String INVALID_GRAPH = "Sửa các lỗi sơ đồ trước khi phát hành.";

    private final JourneyDraftService drafts;
    private final JourneyRepositoryPort journeys;
    private final JourneyGraphRepositoryPort graphs;
    private final JourneyGraphValidator validator;
    private final SegmentService segments;
    private final ProfileService profiles;
    private final ProfileIndexPort index;
    private final ChannelResourceService channels;
    private final JourneyRuntimeRepositoryPort runtime;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final Clock clock;

    public record Audience(
            List<AudienceMember> items, long total, String nextCursor, String audienceKey) {}

    public record AudienceMember(String profileId, String externalId) {}

    public record Published(UUID publicationId, Instant publishedAt, JourneyGraph graph) {}

    public record MessagePreview(
            ChannelResourceService.Channel channel, ChannelResourceService.Preview content) {}

    /** Đếm hồ sơ duy nhất khớp các Segment của một graph đề xuất chưa lưu. */
    public long previewAudienceTotal(JourneyGraph graph) {
        return index.matchAny(encode(expressions(graph)), null, 1).total();
    }

    /** Kết quả xét bản nháp đã lưu có phát hành được tại thời điểm hỏi hay không. */
    public record Readiness(
            long revision, List<String> blockers, List<Issue> issues, Long matchedProfiles) {}

    public record Issue(String step, String message) {}

    /** Gom mọi lý do chặn của {@link #publish} mà không ghi dữ liệu. */
    public Readiness readiness(UUID id) {
        var draft = drafts.getDraft(id);
        var graph = draft.graph();
        var blockers = new ArrayList<String>();
        var journey = drafts.get(id);
        if (!publishable(journey.status())) {
            blockers.add(STOP_FIRST);
        }
        if (runtime.hasInProgress(id)) {
            blockers.add(STILL_RUNNING);
        }

        var validation = validator.validate(graph, JourneyGraphValidation.Mode.PUBLISH);
        Long matched = null;
        if (validation.valid()) {
            matched = previewAudienceTotal(graph);
            if (matched == 0) {
                blockers.add(EMPTY_AUDIENCE);
            }
        } else {
            blockers.add(INVALID_GRAPH);
        }

        var labels =
                graph.nodes().stream()
                        .collect(Collectors.toMap(JourneyGraph.Node::id, JourneyGraph.Node::label));
        var issues =
                validation.issues().stream()
                        .map(
                                issue ->
                                        new Issue(
                                                issue.nodeId() == null
                                                        ? null
                                                        : labels.get(issue.nodeId()),
                                                issue.message()))
                        .toList();
        return new Readiness(draft.revision(), blockers, issues, matched);
    }

    public Audience previewAudience(UUID id, long revision, String cursor, String key, int limit) {
        if (limit < 1 || limit > 100 || cursor != null && !cursor.matches("[a-f0-9]{64}")) {
            throw JourneyRequestException.invalid("cursor", "Tham số phân trang không hợp lệ.");
        }
        var draft = draft(id, revision);
        var snapshot = expressions(draft.graph());
        var audienceKey =
                com.example.cjoagent.layer.domain.model.ProfileValues.id(revision + ":" + snapshot);
        if (cursor != null && !audienceKey.equals(key)) {
            throw conflict("Đối tượng đã thay đổi. Tải lại từ trang đầu.");
        }
        var page = index.matchAny(encode(snapshot), cursor, limit + 1);
        var items =
                page.documents().stream()
                        .limit(limit)
                        .map(profile -> new AudienceMember(profile.id(), profile.externalId()))
                        .toList();
        return new Audience(
                items,
                page.total(),
                page.documents().size() > limit ? items.getLast().profileId() : null,
                audienceKey);
    }

    public MessagePreview previewMessage(UUID id, long revision, UUID nodeId, String externalId) {
        var node =
                draft(id, revision).graph().nodes().stream()
                        .filter(candidate -> candidate.id().equals(nodeId))
                        .findFirst()
                        .orElseThrow(
                                () ->
                                        JourneyRequestException.invalid(
                                                "nodeId", "Không tìm thấy bước gửi."));
        if (!(node.configuration() instanceof JourneyNodeConfig.Send send)
                || send.templateId() == null
                || send.templateVersion() == null
                || send.connectorId() == null) {
            throw JourneyRequestException.invalid("nodeId", "Hoàn thiện cấu hình bước gửi.");
        }
        var template = channels.template(send.templateId(), send.templateVersion());
        if (template.content().connectorId() != send.connectorId()
                || !template.channel().name().equals(node.type().name())) {
            throw JourneyRequestException.invalid("nodeId", "Mẫu gửi không phù hợp với bước này.");
        }
        return new MessagePreview(
                template.channel(),
                channels.preview(
                        new ChannelResourceService.TemplateInput(
                                template.channel(), template.code(), template.content()),
                        externalId));
    }

    public Published publish(UUID id, long revision, String requestId) {
        var draft = draft(id, revision);
        var graph = draft.graph();
        var validation = validate(graph);
        var snapshot = expressions(graph);
        var encoded = encode(snapshot);
        if (index.matchAny(encoded, null, 1).documents().isEmpty()) {
            throw new JourneyRequestException(
                    JourneyRequestException.Kind.UNPROCESSABLE,
                    "JOURNEY_AUDIENCE_EMPTY",
                    EMPTY_AUDIENCE,
                    Map.of());
        }

        return transaction.execute(
                status -> {
                    var locked =
                            journeys.lock(id)
                                    .orElseThrow(
                                            () ->
                                                    JourneyRequestException.missing(
                                                            "JOURNEY_NOT_FOUND",
                                                            "Không tìm thấy Journey."));
                    if (locked.draftRevision() != revision || !locked.hasDraft()) {
                        throw conflict("Bản nháp đã thay đổi.");
                    }
                    if (!publishable(locked.status())) {
                        throw conflict(STOP_FIRST);
                    }
                    snapshot.keySet().stream()
                            .sorted()
                            .forEach(
                                    segment ->
                                            jdbc.queryForList(
                                                    "SELECT id FROM segments WHERE id = ? FOR"
                                                            + " UPDATE",
                                                    Long.class,
                                                    segment));
                    graph.nodes().stream()
                            .filter(node -> node.configuration() instanceof JourneyNodeConfig.Send)
                            .map(
                                    node ->
                                            ((JourneyNodeConfig.Send) node.configuration())
                                                    .connectorId())
                            .distinct()
                            .sorted()
                            .forEach(
                                    connector ->
                                            jdbc.queryForList(
                                                    "SELECT id FROM channel_connectors WHERE id = ?"
                                                            + " FOR UPDATE",
                                                    Long.class,
                                                    connector));
                    if (!snapshot.equals(expressions(graph))
                            || !encoded.equals(encode(snapshot))
                            || !validation.equals(validate(graph))) {
                        throw conflict("Cấu hình đối tượng hoặc tài nguyên đã thay đổi.");
                    }
                    var nodes =
                            graph.nodes().stream()
                                    .map(
                                            node -> {
                                                if (node.configuration()
                                                        instanceof
                                                        JourneyNodeConfig.CheckInteraction check) {
                                                    return new JourneyGraph.Node(
                                                            node.id(),
                                                            node.type(),
                                                            node.label(),
                                                            node.position(),
                                                            new JourneyNodeConfig.CheckInteraction(
                                                                    check.eventType(),
                                                                    check.sendStatus(),
                                                                    validation
                                                                            .interactionSources()
                                                                            .get(node.id())));
                                                }
                                                return node;
                                            })
                                    .toList();
                    if (runtime.hasInProgress(id)) {
                        throw conflict(STILL_RUNNING);
                    }
                    var publicationId = UUID.randomUUID();
                    var publishedAt = java.sql.Timestamp.from(clock.instant());
                    graphs.replaceGraph(
                            id,
                            JourneyGraph.Kind.PUBLISHED,
                            new JourneyGraph(
                                    new JourneyGraph.Metadata(
                                            graph.metadata().timeZone(),
                                            graph.metadata().segmentIds(),
                                            snapshot),
                                    nodes,
                                    graph.edges()));
                    jdbc.update(
                            "DELETE FROM journey_edges WHERE journey_id = ? AND graph_kind ="
                                    + " 'DRAFT'",
                            id.toString());
                    jdbc.update(
                            "DELETE FROM journey_nodes WHERE journey_id = ? AND graph_kind ="
                                    + " 'DRAFT'",
                            id.toString());
                    jdbc.update(
                            """
                            UPDATE journeys SET draft_metadata = NULL, draft_revision = draft_revision + 1,
                                publication_id = ?, published_at = ?, updated_at = ?, status = 'ACTIVE',
                                runtime_revision=runtime_revision+1
                            WHERE id = ?
                            """,
                            publicationId.toString(),
                            publishedAt,
                            publishedAt,
                            id.toString());
                    jdbc.update(
                            """
                            INSERT INTO audit_log (journey_id, action, draft_revision, publication_id, request_id, occurred_at)
                            VALUES (?, 'PUBLISHED', ?, ?, ?, ?)
                            """,
                            id.toString(),
                            revision,
                            publicationId.toString(),
                            requestId,
                            publishedAt);
                    return published(id);
                });
    }

    public Published published(UUID id) {
        return transaction.execute(
                status -> {
                    var journey =
                            journeys.lock(id)
                                    .orElseThrow(
                                            () ->
                                                    JourneyRequestException.missing(
                                                            "JOURNEY_NOT_FOUND",
                                                            "Không tìm thấy Journey."));
                    var graph =
                            graphs.findGraph(id, JourneyGraph.Kind.PUBLISHED)
                                    .orElseThrow(
                                            () ->
                                                    JourneyRequestException.missing(
                                                            "JOURNEY_NOT_PUBLISHED",
                                                            "Journey chưa được phát hành."));
                    var stamp =
                            jdbc.queryForObject(
                                    "SELECT publication_id FROM journeys WHERE id = ?",
                                    String.class,
                                    id.toString());
                    return new Published(UUID.fromString(stamp), journey.publishedAt(), graph);
                });
    }

    private static boolean publishable(String status) {
        return "DRAFT".equals(status) || "INACTIVE".equals(status);
    }

    private Journey.Draft draft(UUID id, long revision) {
        var draft = drafts.getDraft(id);
        if (draft.revision() != revision) {
            throw conflict("Bản nháp đã thay đổi.");
        }
        return draft;
    }

    private JourneyGraphValidation validate(JourneyGraph graph) {
        var validation = validator.validate(graph, JourneyGraphValidation.Mode.PUBLISH);
        if (!validation.valid()) {
            throw new JourneyRequestException(
                    JourneyRequestException.Kind.UNPROCESSABLE,
                    "JOURNEY_GRAPH_INVALID",
                    INVALID_GRAPH,
                    Map.of("issues", validation.issues()));
        }
        return validation;
    }

    private Map<Long, SegmentFilter> expressions(JourneyGraph graph) {
        var snapshot = new LinkedHashMap<Long, SegmentFilter>();
        for (var segment : graph.metadata().segmentIds()) {
            snapshot.put(segment, segments.get(segment).expression());
        }
        return snapshot;
    }

    private List<ProfileIndexPort.Filter> encode(Map<Long, SegmentFilter> snapshot) {
        var fields =
                profiles.fields().stream()
                        .collect(Collectors.toMap(CdpField::id, Function.identity()));
        return snapshot.values().stream()
                .map(
                        expression ->
                                new ProfileIndexPort.Filter(
                                        expression.mode(),
                                        ProfileConditionValidator.encode(expression, fields)))
                .toList();
    }

    private JourneyRequestException conflict(String message) {
        return new JourneyRequestException(
                JourneyRequestException.Kind.CONFLICT,
                "JOURNEY_PUBLICATION_CONFLICT",
                message,
                Map.of());
    }
}
