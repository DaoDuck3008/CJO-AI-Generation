package com.example.cjoagent.layer.application.validation;

import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.cjoagent.layer.application.port.outbound.ProfileImportRepositoryPort;
import com.example.cjoagent.layer.application.service.ChannelResourceService;
import com.example.cjoagent.layer.application.service.ProfileService;
import com.example.cjoagent.layer.application.service.SegmentService;
import com.example.cjoagent.layer.application.support.EmailTracking;
import com.example.cjoagent.layer.domain.enum_constant.ActivationNodeCategory;
import com.example.cjoagent.layer.domain.enum_constant.ActivationNodeType;
import com.example.cjoagent.layer.domain.model.CdpField;
import com.example.cjoagent.layer.domain.model.JourneyGraph;
import com.example.cjoagent.layer.domain.model.JourneyGraph.Edge;
import com.example.cjoagent.layer.domain.model.JourneyGraph.Node;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation.Issue;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation.Mode;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation.Severity;
import com.example.cjoagent.layer.domain.model.JourneyNodeConfig;
import com.example.cjoagent.layer.domain.model.JourneyNodeConfig.CheckCondition;
import com.example.cjoagent.layer.domain.model.JourneyNodeConfig.CheckInteraction;
import com.example.cjoagent.layer.domain.model.JourneyNodeConfig.EventType;
import com.example.cjoagent.layer.domain.model.ProfileValues.Invalid;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class JourneyGraphValidator {
    private static final Set<String> TIME_ZONES = ZoneId.getAvailableZoneIds();
    private static final int MAX_CONDITION_PATHS = 10;

    private final SegmentService segments;
    private final ProfileService profiles;
    private final ChannelResourceService channels;
    private final EmailTracking tracking;

    /** Kiểm tra graph và các tham chiếu MySQL. Các mục chưa hoàn chỉnh chỉ chặn phát hành. */
    @Transactional(readOnly = true)
    public JourneyGraphValidation validate(JourneyGraph graph, Mode mode) {
        var report = new Report(mode);
        validateMetadata(graph.metadata(), report);
        var nodes = indexNodes(graph.nodes(), report);
        var ports = new LinkedHashMap<UUID, List<String>>();
        for (var node : nodes.values()) {
            ports.put(node.id(), outputPorts(node));
        }
        var edges = indexEdges(graph.edges(), nodes, ports, report);
        var order = topologicalOrder(nodes, edges, report);

        boolean needsFields =
                nodes.values().stream()
                        .anyMatch(
                                node ->
                                        node.configuration() instanceof CheckCondition condition
                                                && condition.paths() != null
                                                && condition.paths().stream()
                                                        .anyMatch(
                                                                path ->
                                                                        path != null
                                                                                && path.expression()
                                                                                        != null));
        var fields =
                needsFields
                        ? profiles.fields().stream()
                                .collect(Collectors.toMap(CdpField::id, Function.identity()))
                        : Map.<Long, CdpField>of();
        for (var node : nodes.values()) {
            validateNode(node, fields, report);
            if (node.type().getCategory() == ActivationNodeCategory.CHECK) {
                for (var port : ports.get(node.id())) {
                    if (!edges.outputs().get(node.id()).containsKey(port)) {
                        report.incomplete(
                                "BRANCH_UNCONNECTED",
                                "Nối nhánh hoặc chọn Kết thúc.",
                                node.id(),
                                port,
                                null);
                    }
                }
            }
        }
        if (order.size() == nodes.size()) {
            validatePaths(nodes, edges, order, report);
        }
        return report.result();
    }

    private void validateMetadata(JourneyGraph.Metadata metadata, Report report) {
        if (!TIME_ZONES.contains(metadata.timeZone())) {
            report.error("TIME_ZONE_INVALID", "Chọn múi giờ IANA hợp lệ.", null, null, "timeZone");
        }
        if (metadata.segmentIds() == null || metadata.segmentIds().isEmpty()) {
            report.incomplete(
                    "SEGMENT_REQUIRED", "Chọn ít nhất một Segment.", null, null, "segmentIds");
            return;
        }
        var checked = new HashSet<Long>();
        for (int index = 0; index < metadata.segmentIds().size(); index++) {
            var id = metadata.segmentIds().get(index);
            var path = "segmentIds." + index;
            if (id == null || id <= 0) {
                report.error("SEGMENT_INVALID", "ID Segment không hợp lệ.", null, null, path);
            } else if (checked.add(id)) {
                try {
                    segments.get(id);
                } catch (SegmentService.NotFound ex) {
                    report.error(
                            "SEGMENT_NOT_FOUND",
                            "Không tìm thấy Segment đã chọn.",
                            null,
                            null,
                            path);
                }
            }
        }
    }

    private Map<UUID, Node> indexNodes(List<Node> proposed, Report report) {
        var nodes = new LinkedHashMap<UUID, Node>();
        for (int index = 0; index < proposed.size(); index++) {
            var node = proposed.get(index);
            if (node == null || node.id() == null || node.type() == null) {
                report.error(
                        "NODE_INVALID",
                        "Node cần ID và loại hợp lệ.",
                        node == null ? null : node.id(),
                        null,
                        "nodes." + index);
                continue;
            }
            if (nodes.putIfAbsent(node.id(), node) != null) {
                report.error("NODE_DUPLICATE", "ID node bị trùng.", node.id(), null, "id");
            }
        }
        return nodes;
    }

    private List<String> outputPorts(Node node) {
        return switch (node.type()) {
            case CHECK_INTERACTION -> List.of(JourneyGraph.TRUE, JourneyGraph.FALSE);
            case CHECK_CONDITION -> {
                var ports = new ArrayList<String>();
                if (node.configuration() instanceof CheckCondition condition
                        && condition.paths() != null) {
                    condition.paths().stream()
                            .filter(path -> path != null && path.id() != null)
                            .map(path -> path.id().toString())
                            .distinct()
                            .forEach(ports::add);
                }
                ports.add(JourneyGraph.NOT_MATCHING);
                yield ports;
            }
            default -> List.of(JourneyGraph.NEXT);
        };
    }

    private GraphEdges indexEdges(
            List<Edge> proposed,
            Map<UUID, Node> nodes,
            Map<UUID, List<String>> ports,
            Report report) {
        var outputs = new LinkedHashMap<UUID, Map<String, Edge>>();
        var incoming = new LinkedHashMap<UUID, List<UUID>>();
        for (var id : nodes.keySet()) {
            outputs.put(id, new LinkedHashMap<>());
            incoming.put(id, new ArrayList<>());
        }
        for (int index = 0; index < proposed.size(); index++) {
            var edge = proposed.get(index);
            var path = "edges." + index;
            if (edge == null) {
                report.error("EDGE_INVALID", "Cạnh không hợp lệ.", null, null, path);
                continue;
            }
            var from = edge.sourceNodeId();
            var to = edge.targetNodeId();
            var branch = edge.branchKey();
            if (!nodes.containsKey(from) || (to != null && !nodes.containsKey(to))) {
                report.error(
                        "EDGE_NODE_NOT_FOUND",
                        "Không tìm thấy node ở đầu hoặc cuối cạnh.",
                        from,
                        branch,
                        path);
            } else if (branch == null || !ports.get(from).contains(branch)) {
                report.error(
                        "BRANCH_INVALID", "Cổng này không thuộc node nguồn.", from, branch, path);
            } else if (edge.terminal() == (to != null)) {
                report.error(
                        "EDGE_DESTINATION_INVALID",
                        "Chọn một node đích hoặc Kết thúc.",
                        from,
                        branch,
                        path);
            } else if (from.equals(to)) {
                report.error(
                        "EDGE_SELF_LOOP", "Node không thể nối vào chính nó.", from, branch, path);
            } else if (to != null && isStarter(nodes.get(to))) {
                report.error(
                        "EDGE_INTO_STARTER",
                        "Node Starter không có cạnh đi vào.",
                        from,
                        branch,
                        path);
            } else if (outputs.get(from).putIfAbsent(branch, edge) != null) {
                report.error(
                        "BRANCH_DUPLICATE",
                        "Mỗi cổng chỉ được thiết lập một lần.",
                        from,
                        branch,
                        path);
            } else if (to != null) {
                incoming.get(to).add(from);
            }
        }
        return new GraphEdges(outputs, incoming);
    }

    /** Sắp thứ tự duyệt graph theo cạnh vào để phát hiện chu trình và tính dữ liệu đường đi. */
    private List<UUID> topologicalOrder(Map<UUID, Node> nodes, GraphEdges edges, Report report) {
        var remaining = new HashMap<UUID, Integer>();
        var queue = new ArrayDeque<UUID>();
        for (var id : nodes.keySet()) {
            int count = edges.incoming().get(id).size();
            remaining.put(id, count);
            if (count == 0) {
                queue.addLast(id);
            }
        }
        var order = new ArrayList<UUID>();
        while (!queue.isEmpty()) {
            var id = queue.removeFirst();
            order.add(id);
            for (var edge : edges.outputs().get(id).values()) {
                var target = edge.targetNodeId();
                if (target != null && remaining.merge(target, -1, Integer::sum) == 0) {
                    queue.addLast(target);
                }
            }
        }
        if (order.size() != nodes.size()) {
            report.error(
                    "GRAPH_CYCLE",
                    "Graph có chu trình. Hãy kiểm tra các đường nối.",
                    null,
                    null,
                    "edges");
        }
        return order;
    }

    private void validateNode(Node node, Map<Long, CdpField> fields, Report report) {
        var id = node.id();
        if (node.label() == null || node.label().isBlank()) {
            report.incomplete("NODE_LABEL_REQUIRED", "Nhập tên bước.", id, null, "label");
        } else if (node.label().length() > 255) {
            report.error("NODE_LABEL_TOO_LONG", "Tên bước tối đa 255 ký tự.", id, null, "label");
        }
        if (node.position() == null
                || !Double.isFinite(node.position().x())
                || !Double.isFinite(node.position().y())) {
            report.error(
                    "NODE_POSITION_INVALID", "Tọa độ node không hợp lệ.", id, null, "position");
        }
        var config = node.configuration();
        if (config == null) {
            report.required("configuration", id);
            return;
        }
        if (!JourneyNodeConfig.forType(node.type()).isInstance(config)) {
            report.error(
                    "NODE_CONFIGURATION_INVALID",
                    "Cấu hình không đúng loại node.",
                    id,
                    null,
                    "configuration");
            return;
        }
        switch (config) {
            case JourneyNodeConfig.Scheduled scheduled -> {
                if (scheduled.startAt() == null) {
                    report.required("configuration.startAt", id);
                }
            }
            case JourneyNodeConfig.Recurring recurring -> validateSchedule(id, recurring, report);
            case JourneyNodeConfig.WaitDuration wait -> {
                if (wait.amount() == null) {
                    report.required("configuration.amount", id);
                } else if (wait.amount() <= 0) {
                    report.error(
                            "WAIT_AMOUNT_INVALID",
                            "Thời lượng chờ phải lớn hơn 0.",
                            id,
                            null,
                            "configuration.amount");
                }
                if (wait.unit() == null) {
                    report.required("configuration.unit", id);
                } else if (!List.of("MINUTES", "HOURS", "DAYS", "WEEKS", "MONTHS")
                        .contains(wait.unit())) {
                    report.error(
                            "WAIT_UNIT_INVALID",
                            "Đơn vị chờ không hợp lệ.",
                            id,
                            null,
                            "configuration.unit");
                }
            }
            case JourneyNodeConfig.WaitUntilTime wait -> {
                if (wait.untilAt() == null) {
                    report.required("configuration.untilAt", id);
                }
            }
            case CheckCondition condition -> validateCondition(id, condition, fields, report);
            case CheckInteraction interaction -> validateInteractionConfig(id, interaction, report);
            case JourneyNodeConfig.Send send -> validateSend(node, send, report);
        }
    }

    private void validateSchedule(UUID id, JourneyNodeConfig.Recurring config, Report report) {
        if (config.schedules() == null || config.schedules().isEmpty()) {
            report.required("configuration.schedules", id);
            return;
        }
        for (int index = 0; index < config.schedules().size(); index++) {
            var schedule = config.schedules().get(index);
            var path = "configuration.schedules." + index;
            if (schedule == null) {
                report.error("SCHEDULE_INVALID", "Mốc lịch không hợp lệ.", id, null, path);
                continue;
            }
            if (schedule.startAt() == null) {
                report.required(path + ".startAt", id);
            } else if (config.endAt() != null && !config.endAt().isAfter(schedule.startAt())) {
                report.error(
                        "SCHEDULE_END_INVALID",
                        "Mốc kết thúc phải sau các mốc bắt đầu.",
                        id,
                        null,
                        "configuration.endAt");
            }
            if (schedule.frequency() == null) {
                report.required(path + ".frequency", id);
            }
        }
    }

    private void validateCondition(
            UUID id, CheckCondition config, Map<Long, CdpField> fields, Report report) {
        if (config.paths() == null || config.paths().isEmpty()) {
            report.required("configuration.paths", id);
            return;
        }
        if (config.paths().size() > MAX_CONDITION_PATHS) {
            report.error(
                    "CONDITION_PATH_LIMIT",
                    "Chỉ được khai báo tối đa 10 nhánh điều kiện.",
                    id,
                    null,
                    "configuration.paths");
            return;
        }
        var seen = new HashSet<UUID>();
        for (int index = 0; index < config.paths().size(); index++) {
            var branch = config.paths().get(index);
            var path = "configuration.paths." + index;
            if (branch == null || branch.id() == null) {
                report.error(
                        "CONDITION_PATH_INVALID",
                        "Nhánh điều kiện cần ID ổn định.",
                        id,
                        null,
                        path);
                continue;
            }
            var branchKey = branch.id().toString();
            if (!seen.add(branch.id())) {
                report.error(
                        "CONDITION_PATH_DUPLICATE",
                        "ID nhánh điều kiện bị trùng.",
                        id,
                        branchKey,
                        path + ".id");
            }
            if (branch.label() == null || branch.label().isBlank()) {
                report.incomplete(
                        "CONDITION_PATH_LABEL_REQUIRED",
                        "Nhập tên nhánh.",
                        id,
                        branchKey,
                        path + ".label");
            }
            var expression = branch.expression();
            if (expression == null
                    || expression.mode() == null
                    || expression.conditions() == null
                    || expression.conditions().isEmpty()) {
                report.incomplete(
                        "CONDITION_EXPRESSION_REQUIRED",
                        "Nhập biểu thức cho nhánh.",
                        id,
                        branchKey,
                        path + ".expression");
            } else {
                try {
                    ProfileConditionValidator.encode(expression, fields);
                } catch (Invalid ex) {
                    var fieldPath = path + ".expression";
                    if (!"expression".equals(ex.field())) {
                        fieldPath += "." + ex.field();
                    }
                    report.error(
                            "CONDITION_EXPRESSION_INVALID",
                            ex.getMessage(),
                            id,
                            branchKey,
                            fieldPath);
                }
            }
        }
    }

    private void validateInteractionConfig(UUID id, CheckInteraction config, Report report) {
        if (config.eventType() == null) {
            report.required("configuration.eventType", id);
        } else if (config.eventType() == EventType.SEND_RESULT && config.sendStatus() == null) {
            report.required("configuration.sendStatus", id);
        } else if (config.eventType() != EventType.SEND_RESULT && config.sendStatus() != null) {
            report.error(
                    "INTERACTION_STATUS_INVALID",
                    "Chỉ trạng thái gửi mới nhận kết quả thành công hoặc thất bại.",
                    id,
                    null,
                    "configuration.sendStatus");
        }
    }

    private void validateSend(Node node, JourneyNodeConfig.Send config, Report report) {
        var id = node.id();
        if (config.connectorId() == null) {
            report.required("configuration.connectorId", id);
        }
        if (config.templateId() == null) {
            report.required("configuration.templateId", id);
        }
        if (config.templateVersion() == null) {
            report.required("configuration.templateVersion", id);
        }
        if (config.connectorId() != null && config.connectorId() <= 0) {
            report.error(
                    "CONNECTOR_INVALID",
                    "ID kết nối không hợp lệ.",
                    id,
                    null,
                    "configuration.connectorId");
        }
        if (config.templateId() != null && config.templateId() <= 0) {
            report.error(
                    "TEMPLATE_INVALID",
                    "ID mẫu không hợp lệ.",
                    id,
                    null,
                    "configuration.templateId");
        }
        if (config.templateVersion() != null && config.templateVersion() <= 0) {
            report.error(
                    "TEMPLATE_VERSION_INVALID",
                    "Phiên bản mẫu phải lớn hơn 0.",
                    id,
                    null,
                    "configuration.templateVersion");
        }

        var expected = ChannelResourceService.Channel.valueOf(node.type().name());
        if (config.connectorId() != null && config.connectorId() > 0) {
            try {
                var connector = channels.connection(config.connectorId());
                if (connector.channel() != expected) {
                    report.error(
                            "CONNECTOR_CHANNEL_MISMATCH",
                            "Kết nối không cùng kênh với node.",
                            id,
                            null,
                            "configuration.connectorId");
                } else if ("MISSING_CONFIGURATION".equals(connector.status())) {
                    report.incomplete(
                            "CONNECTOR_NOT_CONFIGURED",
                            "Kết nối chưa được khai báo cấu hình.",
                            id,
                            null,
                            "configuration.connectorId");
                }
            } catch (ProfileImportRepositoryPort.Missing ex) {
                report.error(
                        "CONNECTOR_NOT_FOUND",
                        "Không tìm thấy kết nối.",
                        id,
                        null,
                        "configuration.connectorId");
            }
        }
        if (config.templateId() != null
                && config.templateId() > 0
                && config.templateVersion() != null
                && config.templateVersion() > 0) {
            try {
                var template = channels.template(config.templateId(), config.templateVersion());
                if (template.channel() != expected) {
                    report.error(
                            "TEMPLATE_CHANNEL_MISMATCH",
                            "Mẫu không cùng kênh với node.",
                            id,
                            null,
                            "configuration.templateId");
                } else if (config.connectorId() != null
                        && template.content().connectorId() != config.connectorId()) {
                    report.error(
                            "TEMPLATE_CONNECTOR_MISMATCH",
                            "Mẫu không thuộc kết nối đã chọn.",
                            id,
                            null,
                            "configuration.templateId");
                }
            } catch (ProfileImportRepositoryPort.Missing ex) {
                report.error(
                        "TEMPLATE_VERSION_NOT_FOUND",
                        "Không tìm thấy mẫu hoặc phiên bản đã chọn.",
                        id,
                        null,
                        "configuration.templateVersion");
            }
        }
    }

    /** Gộp các đường từ Starter và dừng việc truy tìm nguồn tại từng bước gửi. */
    private void validatePaths(
            Map<UUID, Node> nodes, GraphEdges edges, List<UUID> order, Report report) {
        long starters = nodes.values().stream().filter(this::isStarter).count();
        if (starters == 0) {
            report.incomplete("STARTER_REQUIRED", "Thêm một node Starter.", null, null, "nodes");
            return;
        }
        if (starters > 1) {
            report.error(
                    "STARTER_DUPLICATE",
                    "Journey chỉ được có một node Starter.",
                    null,
                    null,
                    "nodes");
            return;
        }

        var sourcesAfterNode = new HashMap<UUID, Source>();
        for (var id : order) {
            var node = nodes.get(id);
            Source source = isStarter(node) ? new Source(null, true, false) : null;
            for (var parent : edges.incoming().get(id)) {
                var upstream = sourcesAfterNode.get(parent);
                if (upstream != null) {
                    source = source == null ? upstream : source.merge(upstream);
                }
            }
            if (source == null) {
                report.incomplete(
                        "NODE_UNREACHABLE",
                        "Nối node vào một đường đi từ Starter.",
                        id,
                        null,
                        null);
                continue;
            }
            if (node.type() == ActivationNodeType.CHECK_INTERACTION) {
                validateInteractionSource(node, source, nodes, report);
            }
            sourcesAfterNode.put(
                    id,
                    node.type().getCategory() == ActivationNodeCategory.CHANNEL
                            ? new Source(id, false, false)
                            : source);
        }
    }

    private void validateInteractionSource(
            Node node, Source source, Map<UUID, Node> nodes, Report report) {
        var id = node.id();
        if (source.missing()) {
            report.incomplete(
                    "INTERACTION_SOURCE_REQUIRED",
                    "Mỗi đường tới node phải có bước gửi trước đó.",
                    id,
                    null,
                    "configuration.sourceSendNodeId");
        }
        if (source.ambiguous()) {
            report.incomplete(
                    "INTERACTION_SOURCE_AMBIGUOUS",
                    "Các đường tới node có bước gửi nguồn khác nhau.",
                    id,
                    null,
                    "configuration.sourceSendNodeId");
        }
        if (source.missing() || source.ambiguous()) {
            return;
        }

        if (node.configuration() instanceof CheckInteraction config
                && config.eventType() != null
                && config.eventType() != EventType.SEND_RESULT
                && nodes.get(source.id()).type() != ActivationNodeType.EMAIL) {
            report.error(
                    "INTERACTION_CHANNEL_MISMATCH",
                    "Sự kiện này cần bước gửi Email.",
                    id,
                    null,
                    "configuration.eventType");
            return;
        }
        report.sources.put(id, source.id());
        if (node.configuration() instanceof CheckInteraction config
                && (config.eventType() == EventType.VIEWED
                        || config.eventType() == EventType.CLICKED)
                && nodes.get(source.id()).configuration() instanceof JourneyNodeConfig.Send send) {
            validateTracking(id, config.eventType(), send, report);
        }
    }

    /** Chặn phát hành khi email nguồn không thể tạo ra sự kiện mà node đang chờ. */
    private void validateTracking(
            UUID id, EventType event, JourneyNodeConfig.Send send, Report report) {
        if (send.connectorId() == null
                || send.templateId() == null
                || send.templateVersion() == null) {
            return;
        }
        try {
            if (event == EventType.CLICKED
                    && !EmailTracking.hasButton(
                            channels.template(send.templateId(), send.templateVersion())
                                    .content()
                                    .body())) {
                report.incomplete(
                        "TRACKING_BUTTON_REQUIRED",
                        "Mẫu Email của bước gửi nguồn chưa có nút theo dõi.",
                        id,
                        null,
                        "configuration.eventType");
            }
            if (!tracking.enabled() && !channels.connection(send.connectorId()).demo()) {
                report.incomplete(
                        "TRACKING_URL_REQUIRED",
                        "Cần cấu hình URL công khai để theo dõi email gửi thật.",
                        id,
                        null,
                        "configuration.eventType");
            }
        } catch (ProfileImportRepositoryPort.Missing ignored) {
            // Lỗi tham chiếu đã được báo tại bước gửi.
        }
    }

    private boolean isStarter(Node node) {
        return node.type().getCategory() == ActivationNodeCategory.STARTER;
    }

    private record GraphEdges(
            Map<UUID, Map<String, Edge>> outputs, Map<UUID, List<UUID>> incoming) {}

    private record Source(UUID id, boolean missing, boolean ambiguous) {
        Source merge(Source other) {
            var first = id != null ? id : other.id;
            boolean distinct = id != null && other.id != null && !id.equals(other.id);
            return new Source(
                    first, missing || other.missing, ambiguous || other.ambiguous || distinct);
        }
    }

    private static final class Report {
        private final Mode mode;
        private final List<Issue> issues = new ArrayList<>();
        private final Map<UUID, UUID> sources = new LinkedHashMap<>();

        private Report(Mode mode) {
            this.mode = mode;
        }

        private void required(String path, UUID node) {
            incomplete(
                    "NODE_CONFIGURATION_REQUIRED", "Hoàn thiện cấu hình bước.", node, null, path);
        }

        private void incomplete(
                String code, String message, UUID node, String branch, String path) {
            issues.add(
                    new Issue(
                            code,
                            message,
                            mode == Mode.DRAFT ? Severity.WARNING : Severity.ERROR,
                            node,
                            branch,
                            path));
        }

        private void error(String code, String message, UUID node, String branch, String path) {
            issues.add(new Issue(code, message, Severity.ERROR, node, branch, path));
        }

        private JourneyGraphValidation result() {
            return new JourneyGraphValidation(
                    issues.stream().noneMatch(issue -> issue.severity() == Severity.ERROR),
                    List.copyOf(issues),
                    Collections.unmodifiableMap(sources));
        }
    }
}
