package com.example.cjoagent.layer.application.service;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import com.example.cjoagent.layer.application.port.outbound.CjoGenerationPort.Node;
import com.example.cjoagent.layer.application.port.outbound.CjoGenerationPort.Result;
import com.example.cjoagent.layer.domain.enum_constant.ActivationNodeType;
import com.example.cjoagent.layer.domain.model.CjoDraft;
import com.example.cjoagent.layer.domain.model.CjoDraft.ActivationRequest;
import com.example.cjoagent.layer.domain.model.CjoDraft.NodeBody;
import com.example.cjoagent.layer.domain.model.CjoDraft.NodeRequest;
import com.example.cjoagent.layer.domain.model.CjoDraft.Outcome;
import com.example.cjoagent.layer.domain.model.CjoDraft.Preview;
import com.example.cjoagent.layer.domain.model.JourneyResourceCatalog;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import org.springframework.stereotype.Component;

@Component
public class CjoPreviewMapper {
    public Preview map(CjoDraft draft, Result result, JourneyResourceCatalog resources, boolean extendedJourney) {
        require(result != null && result.status() != null, "Kết quả sinh thiếu trạng thái.");
        if (result.status() != Outcome.GENERATED) {
            var issues = result.issues() == null ? List.<String>of()
                    : result.issues().stream()
                            .filter(Objects::nonNull).map(String::strip).filter(issue -> !issue.isEmpty()).toList();
            require(!issues.isEmpty(), "Kết quả sinh thiếu lý do.");
            return new Preview(result.status(), null, null, List.of(), String.join(" ", issues), result.usage());
        }

        require(validName(result.name()), "Tên activation chưa hợp lệ.");
        var segmentIds = resolveSegmentIds(result, resources);
        var available = CjoNodeCatalog.available(resources, extendedJourney).stream()
                .map(CjoNodeCatalog.NodeSpec::type).collect(Collectors.toSet());
        var nodes = orderedNodes(result.nodes(), available);
        boolean hasEmail = nodes.stream().anyMatch(node -> node.type() == ActivationNodeType.EMAIL);
        boolean hasZns = nodes.stream().anyMatch(node -> node.type() == ActivationNodeType.ZNS);
        require(extendedJourney || !hasEmail || !hasZns,
                "Phiên bản prompt này chưa hỗ trợ trộn EMAIL và ZNS.");
        var references = new HashMap<String, UUID>();
        var upstreamChannels = new HashMap<String, ActivationNodeType>();
        var requests = new ArrayList<NodeRequest>();

        for (Node node : nodes) {
            var previousChannel = upstreamChannels.get(node.previousKey());
            require(node.type() != ActivationNodeType.CHECK_INTERACTION || previousChannel != null,
                    "CHECK_INTERACTION cần một node CHANNEL phía trước.");
            var channel = node.type() == ActivationNodeType.EMAIL || node.type() == ActivationNodeType.ZNS
                    ? node.type() : previousChannel;
            upstreamChannels.put(node.key(), channel);
            UUID id = UUID.randomUUID();
            requests.add(new NodeRequest(node.key(), id,
                    toBody(draft.id(), node, references.get(node.previousKey()), resources, previousChannel)));
            references.put(node.key(), id);
        }

        var activation = new ActivationRequest(draft.campaignId(), result.name(), resources.activationTypeId(), false);
        return new Preview(Outcome.GENERATED, result.segmentKey(), activation, List.copyOf(requests), null,
                result.usage(), segmentIds);
    }

    private List<UUID> resolveSegmentIds(Result result, JourneyResourceCatalog resources) {
        if (Boolean.TRUE.equals(result.useAllSegments())) {
            require(result.segmentKey() == null, "Không dùng đồng thời segmentKey và useAllSegments.");
            require(!resources.segments().isEmpty(), "Danh mục không có segment để sử dụng.");
            return resources.segments().values().stream().map(JourneyResourceCatalog.Resource::id).distinct().sorted().toList();
        }
        require(result.segmentKey() != null && resources.segments().containsKey(result.segmentKey()),
                "Segment nằm ngoài danh mục.");
        return List.of(resources.segments().get(result.segmentKey()).id());
    }

    private List<Node> orderedNodes(List<Node> nodes, Set<ActivationNodeType> available) {
        require(nodes != null && !nodes.isEmpty() && nodes.size() <= 50, "Số lượng node phải từ 1 đến 50.");
        var byKey = new HashMap<String, Node>();
        var children = new HashMap<String, List<Node>>();
        var roots = new ArrayList<Node>();
        for (Node node : nodes) {
            require(node != null && node.key() != null && !node.key().isBlank(), "Node thiếu khóa tham chiếu.");
            require(node.type() != null && available.contains(node.type()), "Loại node chưa được hỗ trợ với cấu hình hiện tại.");
            require(validName(node.name()), "Tên node chưa hợp lệ: " + node.key());
            require(byKey.putIfAbsent(node.key(), node) == null, "Khóa node bị trùng: " + node.key());
            if (node.previousKey() == null) {
                roots.add(node);
            } else {
                children.computeIfAbsent(node.previousKey(), key -> new ArrayList<>()).add(node);
            }
        }
        require(roots.size() == 1 && roots.getFirst().type() == ActivationNodeType.SCHEDULED
                && roots.getFirst().previousCheck() == null, "Cần đúng một node gốc SCHEDULED.");
        children.forEach((key, successors) -> validateChildren(key, successors, byKey));
        var queue = new ArrayDeque<>(roots);
        var ordered = new ArrayList<Node>();
        while (!queue.isEmpty()) {
            Node node = queue.remove();
            var successors = children.getOrDefault(node.key(), List.of());
            require(!isBinaryCheck(node.type()) || successors.size() == 2,
                    node.type() + " cần đủ hai nhánh.");
            ordered.add(node);
            queue.addAll(successors);
        }
        require(ordered.size() == nodes.size(), "Hành trình có node không nối được từ gốc.");
        return ordered;
    }

    private void validateChildren(String key, List<Node> successors, Map<String, Node> nodes) {
        Node parent = nodes.get(key);
        require(parent != null, "Không tìm thấy node cha: " + key);
        require(successors.stream().noneMatch(node -> node.type() == ActivationNodeType.SCHEDULED),
                "SCHEDULED chỉ được dùng làm node gốc.");
        if (isBinaryCheck(parent.type())) {
            require(successors.size() == 2 && successors.getFirst().previousCheck() != null
                    && successors.getLast().previousCheck() != null
                    && !Objects.equals(successors.getFirst().previousCheck(), successors.getLast().previousCheck()),
                    parent.type() + " cần một nhánh true và một nhánh false.");
        } else {
            require(successors.size() == 1 && successors.getFirst().previousCheck() == null,
                    "Node thường chỉ có tối đa một node con và không dùng previousCheck.");
        }
    }

    private boolean isBinaryCheck(ActivationNodeType type) {
        return type == ActivationNodeType.CHECK_INTERACTION || type == ActivationNodeType.CHECK_CONDITION;
    }

    private NodeBody toBody(UUID draftId, Node node, UUID previousId, JourneyResourceCatalog resources,
            ActivationNodeType previousChannel) {
        UUID connectorId = null;
        UUID credentialId = null;
        UUID templateId = null;
        String znsTemplateId = null;
        require(node.type() == ActivationNodeType.EMAIL || node.type() == ActivationNodeType.ZNS
                        || node.templateKey() == null,
                "templateKey chỉ dành cho node CHANNEL.");
        var config = JsonNodeFactory.instance.objectNode();
        switch (node.type()) {
            case SCHEDULED -> config.putObject("scheduled").put("startAt", startAt(node.configuration()));
            case WAIT_DURATION -> {
                var wait = configuration(node.configuration(), "waitDuration", Set.of("amount", "unit"));
                var unit = wait.path("unit").asText();
                require(wait.path("amount").isIntegralNumber() && wait.path("amount").canConvertToInt()
                        && wait.path("amount").asInt() > 0
                        && CjoNodeCatalog.WAIT_UNITS.contains(unit),
                        "Cấu hình waitDuration chưa hợp lệ.");
                config.putObject("waitDuration").put("amount", wait.path("amount").asInt()).put("unit", unit);
            }
            case CHECK_INTERACTION -> {
                var check = configuration(node.configuration(), "checkInteraction", Set.of("action", "status"));
                var action = check.path("action").asText();
                var actions = previousChannel == ActivationNodeType.ZNS
                        ? CjoNodeCatalog.ZNS_ACTIONS : CjoNodeCatalog.EMAIL_ACTIONS;
                require(actions.contains(action), "Action checkInteraction chưa hợp lệ cho kênh đang dùng.");
                var checkConfig = config.putObject("checkInteraction").put("action", action);
                if (action.equals("SENT")) {
                    var status = check.path("status").asText();
                    require(CjoNodeCatalog.SEND_STATUSES.contains(status),
                            "Action SENT cần trạng thái SUCCESS hoặc FAILED.");
                    checkConfig.put("status", status);
                } else {
                    require(!check.hasNonNull("status"), "Chỉ thêm status cho action SENT.");
                }
            }
            case CHECK_CONDITION ->
                    config.set("checkCondition", mapCheckCondition(node.configuration(), resources));
            case EMAIL -> {
                require(node.configuration() == null || node.configuration().isNull()
                                || (node.configuration().isObject() && node.configuration().isEmpty()),
                        "Cấu hình EMAIL được lấy từ danh mục.");
                var template = node.templateKey() == null ? null : resources.templates().get(node.templateKey());
                require(template != null, "Mẫu email nằm ngoài danh mục: " + node.templateKey());
                connectorId = resources.emailChannel().connectorId();
                credentialId = resources.emailChannel().credentialId();
                templateId = template.id();
                config.putObject("email").put("senderEmail", resources.emailChannel().senderEmail());
            }
            case ZNS -> {
                var template = node.templateKey() == null ? null : resources.znsTemplates().get(node.templateKey());
                require(template != null, "Mẫu ZNS nằm ngoài danh mục: " + node.templateKey());
                connectorId = resources.znsChannel().connectorId();
                credentialId = resources.znsChannel().credentialId();
                znsTemplateId = template.id();
                config.set("zns", mapZnsConfiguration(node.configuration(), template, resources));
            }
            default -> throw new IllegalArgumentException("Loại node chưa hỗ trợ tạo bản nháp.");
        }
        return new NodeBody(draftId, node.name(), node.type().getCategory(), node.type(),
                previousId, node.previousCheck(), connectorId, credentialId, templateId, znsTemplateId, config, false);
    }

    private JsonNode mapCheckCondition(JsonNode configuration, JourneyResourceCatalog resources) {
        var check = configuration(configuration, "checkCondition", Set.of("logicalOperator", "conditionGroups"));
        var config = JsonNodeFactory.instance.objectNode().put("logicalOperator", logicalOperator(check));
        var groups = check.path("conditionGroups");
        require(groups.isArray() && !groups.isEmpty(), "CHECK_CONDITION cần ít nhất một conditionGroup.");
        var mappedGroups = config.putArray("conditionGroups");
        for (var group : groups) {
            require(onlyFields(group, Set.of("logicalOperator", "conditionItems")), "Condition group sai cấu trúc.");
            var items = group.path("conditionItems");
            require(items.isArray() && !items.isEmpty(), "Condition group cần ít nhất một conditionItem.");
            var mappedItems = mappedGroups.addObject().put("logicalOperator", logicalOperator(group))
                    .putArray("conditionItems");
            for (var item : items) {
                require(onlyFields(item, Set.of("fieldKey", "comparisonOperator", "cdpFieldValue")),
                        "Condition item sai cấu trúc.");
                var fieldKey = item.path("fieldKey").asText();
                var field = resources.cdpFields().get(fieldKey);
                require(field != null, "CDP field của CHECK_CONDITION nằm ngoài danh mục: " + fieldKey);
                require("EQUAL".equals(item.path("comparisonOperator").asText()),
                        "CHECK_CONDITION hiện chỉ hỗ trợ toán tử EQUAL.");
                var value = item.path("cdpFieldValue");
                require(value.isTextual() && !value.asText().isBlank(), "EQUAL cần cdpFieldValue dạng chuỗi.");
                mappedItems.addObject().put("cdpFieldId", field.id().toString())
                        .put("comparisonOperator", "EQUAL").put("cdpFieldValue", value.asText().strip());
            }
        }
        return config;
    }

    private String logicalOperator(JsonNode condition) {
        var operator = condition.path("logicalOperator").asText();
        require("AND".equals(operator) || "OR".equals(operator), "logicalOperator phải là AND hoặc OR.");
        return operator;
    }

    private JsonNode mapZnsConfiguration(JsonNode configuration, JourneyResourceCatalog.ZnsTemplate template,
            JourneyResourceCatalog resources) {
        var mappings = configuration(configuration, "zns", Set.of("fieldMappings")).path("fieldMappings");
        require(mappings.isArray(), "ZNS cần configuration.zns.fieldMappings dạng mảng.");
        var required = Set.copyOf(template.requiredParameters());
        var fields = new HashMap<String, UUID>();
        for (var mapping : mappings) {
            require(onlyFields(mapping, Set.of("outputField", "fieldKey")), "Mapping ZNS có cấu trúc không hợp lệ.");
            var output = mapping.path("outputField").asText();
            var source = resources.cdpFields().get(mapping.path("fieldKey").asText());
            require(required.contains(output), "Biến ZNS nằm ngoài mẫu: " + output);
            require(source != null, "CDP field của biến ZNS nằm ngoài danh mục: " + output);
            require(fields.putIfAbsent(output, source.id()) == null, "Mapping ZNS bị trùng: " + output);
        }
        require(fields.keySet().equals(required), "Thiếu mapping biến bắt buộc của mẫu ZNS.");
        var config = JsonNodeFactory.instance.objectNode();
        var mapped = config.putArray("fieldMappings");
        template.requiredParameters().forEach(output -> mapped.addObject()
                .put("outputField", output).put("cdpFieldId", fields.get(output).toString()));
        return config;
    }

    private String startAt(JsonNode configuration) {
        var text = configuration(configuration, "scheduled", Set.of("startAt")).path("startAt").asText();
        try {
            return Instant.parse(text).toString();
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("scheduled.startAt phải là thời điểm ISO-8601.", ex);
        }
    }

    private JsonNode configuration(JsonNode node, String key, Set<String> allowedFields) {
        require(node != null && node.path(key).isObject(), "Thiếu cấu hình " + key + ".");
        var value = node.path(key);
        require(onlyFields(node, Set.of(key)) && onlyFields(value, allowedFields),
                "Có trường ngoài schema cấu hình " + key + ".");
        return value;
    }

    private boolean onlyFields(JsonNode node, Set<String> allowedFields) {
        return node.isObject() && allowedFields.containsAll(node.properties().stream().map(Map.Entry::getKey).toList());
    }

    private boolean validName(String name) {
        return name != null && !name.isBlank() && name.length() <= 255;
    }

    private void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }
}
