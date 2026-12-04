package com.example.cjopoc.layer.application.service;

import java.util.List;
import java.util.Map;
import com.example.cjopoc.layer.domain.enum_constant.ActivationNodeType;
import com.example.cjopoc.layer.domain.model.DemoResources;

public final class CjoNodeCatalog {
    public static final List<String> WAIT_UNITS = List.of("MINUTES", "HOURS", "DAYS", "WEEKS", "MONTHS");
    public static final List<String> EMAIL_ACTIONS = List.of("CLICK", "VIEW", "SENT");
    public static final List<String> ZNS_ACTIONS = List.of("SENT");
    public static final List<String> SEND_STATUSES = List.of("SUCCESS", "FAILED");

    private static final List<NodeSpec> NODE_TYPES = List.of(
            new NodeSpec(ActivationNodeType.SCHEDULED, null, Map.of(
                    "configuration", Map.of("scheduled", Map.of("startAt", "2027-01-15T08:00:00+07:00")))),
            new NodeSpec(ActivationNodeType.WAIT_DURATION, null, Map.of(
                    "configuration", Map.of("waitDuration", Map.of("amount", 24, "unit", "HOURS")))),
            new NodeSpec(ActivationNodeType.CHECK_INTERACTION, null, Map.of(
                    "configuration", Map.of("checkInteraction", Map.of("action", "SENT", "status", "SUCCESS")))),
            new NodeSpec(ActivationNodeType.EMAIL, "EMAIL", Map.of("templateKey", "<email-template-alias>")),
            new NodeSpec(ActivationNodeType.ZNS, "PHONE", Map.of(
                    "templateKey", "<zns-template-alias>", "configuration", Map.of(
                            "zns", Map.of("fieldMappings", List.of(Map.of(
                                    "outputField", "<template-variable>", "fieldKey", "<cdp-field-alias>")))))));

    private CjoNodeCatalog() {}

    public static List<NodeSpec> available(DemoResources resources) {
        return NODE_TYPES.stream()
                .filter(spec -> switch (spec.type()) {
                    case EMAIL -> resources.emailChannel() != null && !resources.templates().isEmpty();
                    case ZNS -> resources.znsChannel() != null && !resources.znsTemplates().isEmpty();
                    default -> true;
                })
                .toList();
    }

    public static Map<String, Object> generationContract(DemoResources resources) {
        return Map.of(
                "nodeTypes", available(resources).stream().map(spec -> Map.of(
                        "type", spec.type().name(), "category", spec.type().getCategory().name(),
                        "contactType", spec.contactType() == null ? "ANY" : spec.contactType(),
                        "exampleFields", spec.exampleFields())).toList(),
                "nodeFields", List.of("key", "previousKey", "previousCheck", "type", "name", "templateKey", "configuration"),
                "rootType", ActivationNodeType.SCHEDULED.name(),
                "segmentSelection", "If the user does not mention a segment, output useAllSegments: true and omit "
                        + "segmentKey. This selects all segments in allowedResources.segments. If the user names one "
                        + "segment, use its allowed alias as segmentKey and omit useAllSegments.",
                "waitUnits", WAIT_UNITS,
                "interactionActions", Map.of("EMAIL", EMAIL_ACTIONS, "ZNS", ZNS_ACTIONS),
                "sentStatuses", SEND_STATUSES,
                "channelPolicy", "One contact type per journey. Do not mix EMAIL and ZNS.");
    }

    public record NodeSpec(ActivationNodeType type, String contactType, Map<String, Object> exampleFields) {}
}
