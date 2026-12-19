package com.example.cjoagent.layer.application.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.example.cjoagent.layer.domain.enum_constant.ActivationNodeType;
import com.example.cjoagent.layer.domain.model.JourneyResourceCatalog;

public final class CjoNodeCatalog {
    public static final List<String> WAIT_UNITS =
            List.of("MINUTES", "HOURS", "DAYS", "WEEKS", "MONTHS");
    public static final List<String> EMAIL_ACTIONS = List.of("CLICK", "VIEW", "SENT");
    public static final List<String> ZNS_ACTIONS = List.of("SENT");
    public static final List<String> SEND_STATUSES = List.of("SUCCESS", "FAILED");

    private static final Set<String> EARLIER_PROMPTS = Set.of("v1", "v2", "v3", "v3.1", "v4");

    private static final List<NodeSpec> NODE_TYPES =
            List.of(
                    new NodeSpec(
                            ActivationNodeType.SCHEDULED,
                            null,
                            Map.of(
                                    "configuration",
                                    Map.of(
                                            "scheduled",
                                            Map.of("startAt", "2027-01-15T08:00:00+07:00")))),
                    new NodeSpec(
                            ActivationNodeType.WAIT_DURATION,
                            null,
                            Map.of(
                                    "configuration",
                                    Map.of("waitDuration", Map.of("amount", 24, "unit", "HOURS")))),
                    new NodeSpec(
                            ActivationNodeType.CHECK_INTERACTION,
                            null,
                            Map.of(
                                    "configuration",
                                    Map.of(
                                            "checkInteraction",
                                            Map.of("action", "SENT", "status", "SUCCESS")))),
                    new NodeSpec(
                            ActivationNodeType.CHECK_CONDITION,
                            null,
                            Map.of(
                                    "configuration",
                                    Map.of(
                                            "checkCondition",
                                            Map.of(
                                                    "logicalOperator",
                                                    "AND",
                                                    "conditionGroups",
                                                    List.of(
                                                            Map.of(
                                                                    "logicalOperator",
                                                                    "AND",
                                                                    "conditionItems",
                                                                    List.of(
                                                                            Map.of(
                                                                                    "fieldKey",
                                                                                    "<cdp-field-alias>",
                                                                                    "comparisonOperator",
                                                                                    "EQUAL",
                                                                                    "cdpFieldValue",
                                                                                    "Gold")))))))),
                    new NodeSpec(
                            ActivationNodeType.EMAIL,
                            "EMAIL",
                            Map.of("templateKey", "<email-template-alias>")),
                    new NodeSpec(
                            ActivationNodeType.ZNS,
                            "PHONE",
                            Map.of(
                                    "templateKey",
                                    "<zns-template-alias>",
                                    "configuration",
                                    Map.of(
                                            "zns",
                                            Map.of(
                                                    "fieldMappings",
                                                    List.of(
                                                            Map.of(
                                                                    "outputField",
                                                                    "<template-variable>",
                                                                    "fieldKey",
                                                                    "<cdp-field-alias>")))))));

    private CjoNodeCatalog() {}

    /** Xác định phiên bản prompt hỗ trợ điều kiện hồ sơ và hành trình kết hợp nhiều kênh. */
    public static boolean supportsExtendedJourney(String promptVersion) {
        return !EARLIER_PROMPTS.contains(promptVersion);
    }

    /** Chọn loại node theo phiên bản prompt và tài nguyên mà yêu cầu hiện tại có thể dùng. */
    public static List<NodeSpec> available(
            JourneyResourceCatalog resources, boolean extendedJourney) {
        return NODE_TYPES.stream()
                .filter(
                        spec ->
                                switch (spec.type()) {
                                    case CHECK_CONDITION ->
                                            extendedJourney && !resources.cdpFields().isEmpty();
                                    case EMAIL -> !resources.templates().isEmpty();
                                    case ZNS -> !resources.znsTemplates().isEmpty();
                                    default -> true;
                                })
                .toList();
    }

    /** Tạo danh sách loại node, action và alias thuộc tính để giới hạn đầu ra của bộ sinh. */
    public static Map<String, Object> generationCapabilities(
            JourneyResourceCatalog resources, boolean extendedJourney) {
        var types = available(resources, extendedJourney).stream().map(NodeSpec::type).toList();
        var actions = new LinkedHashMap<String, List<String>>();
        if (types.contains(ActivationNodeType.EMAIL)) {
            actions.put("EMAIL", EMAIL_ACTIONS);
        }
        if (types.contains(ActivationNodeType.ZNS)) {
            actions.put("ZNS", ZNS_ACTIONS);
        }
        return Map.of(
                "nodeTypes", types.stream().map(ActivationNodeType::name).toList(),
                "interactionActions", actions,
                "cdpFields", resources.cdpFields().keySet().stream().sorted().toList());
    }

    /** Mô tả hợp đồng sinh gồm trường JSON, quy tắc chọn Segment và hành vi của các loại node. */
    public static Map<String, Object> generationContract(
            JourneyResourceCatalog resources, boolean extendedJourney) {
        return Map.of(
                "nodeTypes",
                available(resources, extendedJourney).stream()
                        .map(
                                spec ->
                                        Map.of(
                                                "type",
                                                spec.type().name(),
                                                "category",
                                                spec.type().getCategory().name(),
                                                "contactType",
                                                spec.contactType() == null
                                                        ? "ANY"
                                                        : spec.contactType(),
                                                "exampleFields",
                                                spec.exampleFields()))
                        .toList(),
                "nodeFields",
                List.of(
                        "key",
                        "previousKey",
                        "previousCheck",
                        "type",
                        "name",
                        "templateKey",
                        "configuration"),
                "rootType",
                ActivationNodeType.SCHEDULED.name(),
                "segmentSelection",
                "If the user does not mention a segment, output useAllSegments: true and omit"
                    + " segmentKey. This selects all segments in allowedResources.segments. If the"
                    + " user names one segment, use its allowed alias as segmentKey and omit"
                    + " useAllSegments.",
                "waitUnits",
                WAIT_UNITS,
                "interactionActions",
                Map.of("EMAIL", EMAIL_ACTIONS, "ZNS", ZNS_ACTIONS),
                "sentStatuses",
                SEND_STATUSES,
                "channelPolicy",
                extendedJourney
                        ? "Each CHANNEL uses its own contact type on the same profile."
                        : "One contact type per journey. Do not mix EMAIL and ZNS.");
    }

    public record NodeSpec(
            ActivationNodeType type, String contactType, Map<String, Object> exampleFields) {}
}
