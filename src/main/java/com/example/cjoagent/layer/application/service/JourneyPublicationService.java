package com.example.cjoagent.layer.application.service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.example.cjoagent.layer.application.port.outbound.JourneyGraphRepositoryPort;
import com.example.cjoagent.layer.application.port.outbound.JourneyRepositoryPort;
import com.example.cjoagent.layer.application.port.outbound.JourneyRuntimeRepositoryPort;
import com.example.cjoagent.layer.application.port.outbound.ProfileIndex;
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
    private final JourneyDraftService drafts;
    private final JourneyRepositoryPort journeys;
    private final JourneyGraphRepositoryPort graphs;
    private final JourneyGraphValidator validator;
    private final SegmentService segments;
    private final ProfileService profiles;
    private final ProfileIndex index;
    private final ChannelResources channels;
    private final JourneyRuntimeRepositoryPort runtime;
    private final JourneySchedulePreviewService schedules;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;

    public record Audience(
            List<AudienceMember> items, long total, String nextCursor, String audienceKey) {}

    public record AudienceMember(String profileId, String externalId) {}

    public record Published(UUID publicationId, Instant publishedAt, JourneyGraph graph) {}

    public record MessagePreview(
            ChannelResources.Channel channel, ChannelResources.Preview content) {}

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
                        new ChannelResources.TemplateInput(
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
                    "Không có hồ sơ khớp với đối tượng đã chọn.",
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
                    if (!"DRAFT".equals(locked.status()) && !"PUBLISHED".equals(locked.status())) {
                        throw conflict("Trạng thái Journey hiện không cho phép phát hành.");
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
                    if (locked.publishedAt() != null
                            && "OPEN"
                                    .equals(
                                            jdbc.queryForObject(
                                                    "SELECT enrollment_state FROM journeys WHERE"
                                                            + " id=?",
                                                    String.class,
                                                    id.toString()))) {
                        throw conflict("Ngừng ghi danh hoặc dừng Journey trước khi phát hành lại.");
                    }
                    if (Boolean.TRUE.equals(
                            jdbc.queryForObject(
                                    "SELECT EXISTS(SELECT 1 FROM active_enrollments WHERE"
                                            + " journey_id=?)",
                                    Boolean.class,
                                    id.toString()))) {
                        throw conflict("Journey còn khách đang chạy.");
                    }
                    var publicationId = UUID.randomUUID();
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
                                publication_id = ?, published_at = CURRENT_TIMESTAMP(6), status = 'PUBLISHED',
                                enrollment_state='OPEN',execution_state='RUNNING',runtime_revision=runtime_revision+1
                            WHERE id = ?
                            """,
                            publicationId.toString(),
                            id.toString());
                    jdbc.update(
                            """
                            INSERT INTO audit_log (journey_id, action, draft_revision, publication_id, request_id)
                            VALUES (?, 'PUBLISHED', ?, ?, ?)
                            """,
                            id.toString(),
                            revision,
                            publicationId.toString(),
                            requestId);
                    var published = published(id);
                    var starter =
                            published.graph().nodes().stream()
                                    .filter(
                                            node ->
                                                    node.configuration()
                                                                    instanceof
                                                                    JourneyNodeConfig.Scheduled
                                                            || node.configuration()
                                                                    instanceof
                                                                    JourneyNodeConfig.Recurring)
                                    .findFirst()
                                    .orElseThrow();
                    var firstDue =
                            schedules
                                    .nextOccurrences(
                                            starter.configuration(),
                                            published.graph().metadata().timeZone(),
                                            published.publishedAt(),
                                            1)
                                    .stream()
                                    .map(
                                            item ->
                                                    Instant.parse(item.utcIso())
                                                            .plusNanos(500)
                                                            .truncatedTo(
                                                                    java.time.temporal.ChronoUnit
                                                                            .MICROS))
                                    .findFirst()
                                    .orElse(null);
                    runtime.initialize(
                            new JourneyRuntimeRepositoryPort.Publication(
                                    id, publicationId, published.publishedAt(), published.graph()),
                            firstDue);
                    return published;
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
                    "Sửa các lỗi sơ đồ trước khi phát hành.",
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

    private List<ProfileIndex.Filter> encode(Map<Long, SegmentFilter> snapshot) {
        var fields =
                profiles.fields().stream()
                        .collect(Collectors.toMap(CdpField::id, Function.identity()));
        return snapshot.values().stream()
                .map(
                        expression ->
                                new ProfileIndex.Filter(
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
