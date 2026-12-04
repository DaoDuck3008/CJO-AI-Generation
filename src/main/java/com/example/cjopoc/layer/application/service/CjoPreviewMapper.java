package com.example.cjopoc.layer.application.service;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import com.example.cjopoc.layer.application.port.outbound.CjoGenerationPort.Node;
import com.example.cjopoc.layer.application.port.outbound.CjoGenerationPort.Result;
import com.example.cjopoc.layer.domain.enum_constant.ActivationNodeType;
import com.example.cjopoc.layer.domain.model.CjoDraft;
import com.example.cjopoc.layer.domain.model.CjoDraft.ActivationRequest;
import com.example.cjopoc.layer.domain.model.CjoDraft.NodeBody;
import com.example.cjopoc.layer.domain.model.CjoDraft.NodeRequest;
import com.example.cjopoc.layer.domain.model.CjoDraft.Outcome;
import com.example.cjopoc.layer.domain.model.CjoDraft.Preview;
import com.example.cjopoc.layer.domain.model.DemoResources;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import org.springframework.stereotype.Component;

@Component
public class CjoPreviewMapper {
    private static final Set<ActivationNodeType> SUPPORTED_TYPES = Set.of(
            ActivationNodeType.SCHEDULED, ActivationNodeType.EMAIL,
            ActivationNodeType.WAIT_DURATION, ActivationNodeType.CHECK_INTERACTION);

    public Preview map(CjoDraft draft, Result result, DemoResources resources) {
        require(result != null && result.status() != null, "Kết quả sinh thiếu trạng thái.");
        if (result.status() != Outcome.GENERATED) {
            var issues = result.issues() == null ? List.<String>of()
                    : result.issues().stream()
                            .filter(Objects::nonNull).map(String::strip).filter(issue -> !issue.isEmpty()).toList();
            require(!issues.isEmpty(), "Kết quả sinh thiếu lý do.");
            return new Preview(result.status(), null, null, List.of(), String.join(" ", issues), result.usage());
        }

        require(validName(result.name()), "Tên activation chưa hợp lệ.");
        require(result.segmentKey() != null && resources.segments().containsKey(result.segmentKey()),
                "Segment nằm ngoài danh mục.");
        var nodes = orderedNodes(result.nodes());
        var references = new HashMap<String, UUID>();
        var upstreamEmail = new HashSet<String>();
        var requests = new ArrayList<NodeRequest>();

        for (Node node : nodes) {
            boolean hasEarlierEmail = upstreamEmail.contains(node.previousKey());
            require(node.type() != ActivationNodeType.CHECK_INTERACTION || hasEarlierEmail,
                    "CHECK_INTERACTION cần một node EMAIL phía trước.");
            if (hasEarlierEmail || node.type() == ActivationNodeType.EMAIL) {
                upstreamEmail.add(node.key());
            }
            UUID id = UUID.randomUUID();
            requests.add(new NodeRequest(node.key(), id,
                    toBody(draft.id(), node, references.get(node.previousKey()), resources)));
            references.put(node.key(), id);
        }

        var activation = new ActivationRequest(draft.campaignId(), result.name(), resources.activationTypeId(), false);
        return new Preview(Outcome.GENERATED, result.segmentKey(), activation, List.copyOf(requests), null, result.usage());
    }

    private List<Node> orderedNodes(List<Node> nodes) {
        require(nodes != null && !nodes.isEmpty() && nodes.size() <= 50, "Số lượng node phải từ 1 đến 50.");
        var byKey = new HashMap<String, Node>();
        var children = new HashMap<String, List<Node>>();
        var roots = new ArrayList<Node>();
        for (Node node : nodes) {
            require(node != null && node.key() != null && !node.key().isBlank(), "Node thiếu khóa tham chiếu.");
            require(node.type() != null && SUPPORTED_TYPES.contains(node.type()), "Loại node nằm ngoài phạm vi demo.");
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
            require(node.type() != ActivationNodeType.CHECK_INTERACTION || successors.size() == 2,
                    "CHECK_INTERACTION cần đủ hai nhánh.");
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
        if (parent.type() == ActivationNodeType.CHECK_INTERACTION) {
            require(successors.size() == 2 && successors.getFirst().previousCheck() != null
                    && successors.getLast().previousCheck() != null
                    && !Objects.equals(successors.getFirst().previousCheck(), successors.getLast().previousCheck()),
                    "CHECK_INTERACTION cần một nhánh true và một nhánh false.");
        } else {
            require(successors.size() == 1 && successors.getFirst().previousCheck() == null,
                    "Node thường chỉ có tối đa một node con và không dùng previousCheck.");
        }
    }

    private NodeBody toBody(UUID draftId, Node node, UUID previousId, DemoResources resources) {
        UUID connectorId = null;
        UUID credentialId = null;
        UUID templateId = null;
        var config = JsonNodeFactory.instance.objectNode();
        switch (node.type()) {
            case SCHEDULED -> config.putObject("scheduled").put("startAt", startAt(node.configuration()));
            case WAIT_DURATION -> {
                var wait = configuration(node.configuration(), "waitDuration");
                var unit = wait.path("unit").asText();
                require(wait.path("amount").isIntegralNumber() && wait.path("amount").canConvertToInt()
                        && wait.path("amount").asInt() > 0
                        && Set.of("MINUTES", "HOURS", "DAYS", "WEEKS", "MONTHS").contains(unit),
                        "Cấu hình waitDuration chưa hợp lệ.");
                config.putObject("waitDuration").put("amount", wait.path("amount").asInt()).put("unit", unit);
            }
            case CHECK_INTERACTION -> {
                var check = configuration(node.configuration(), "checkInteraction");
                var action = check.path("action").asText();
                require(Set.of("CLICK", "VIEW", "SENT").contains(action), "Action checkInteraction chưa hợp lệ.");
                var checkConfig = config.putObject("checkInteraction").put("action", action);
                if (action.equals("SENT")) {
                    var status = check.path("status").asText();
                    require(Set.of("SUCCESS", "FAILED").contains(status),
                            "Action SENT cần trạng thái SUCCESS hoặc FAILED.");
                    checkConfig.put("status", status);
                }
            }
            case EMAIL -> {
                var template = node.templateKey() == null ? null : resources.templates().get(node.templateKey());
                require(template != null, "Mẫu email nằm ngoài danh mục: " + node.templateKey());
                connectorId = resources.emailChannel().connectorId();
                credentialId = resources.emailChannel().credentialId();
                templateId = template.id();
                config.putObject("email").put("senderEmail", resources.emailChannel().senderEmail());
            }
            default -> throw new IllegalArgumentException("Loại node nằm ngoài phạm vi demo.");
        }
        return new NodeBody(draftId, node.name(), node.type().getCategory(), node.type(),
                previousId, node.previousCheck(), connectorId, credentialId, templateId, config, false);
    }

    private String startAt(JsonNode configuration) {
        var text = configuration(configuration, "scheduled").path("startAt").asText();
        try {
            return Instant.parse(text).toString();
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("scheduled.startAt phải là thời điểm ISO-8601.", ex);
        }
    }

    private JsonNode configuration(JsonNode node, String key) {
        require(node != null && node.path(key).isObject(), "Thiếu cấu hình " + key + ".");
        return node.path(key);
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
