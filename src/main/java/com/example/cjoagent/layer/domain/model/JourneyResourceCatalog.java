package com.example.cjoagent.layer.domain.model;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public record JourneyResourceCatalog(
        UUID activationTypeId,
        Map<String, Resource> segments,
        Map<String, SendTemplate> templates,
        Map<String, SendTemplate> znsTemplates,
        Map<String, CdpField> cdpFields,
        Map<Long, Connection> connections) {
    public JourneyResourceCatalog {
        segments = Map.copyOf(segments);
        templates = Map.copyOf(templates);
        znsTemplates = Map.copyOf(znsTemplates);
        cdpFields = Map.copyOf(cdpFields);
        connections = Map.copyOf(connections);
    }

    public JourneyResourceCatalog withSegments(Map<String, Resource> selectedSegments) {
        return new JourneyResourceCatalog(
                activationTypeId,
                selectedSegments,
                templates,
                znsTemplates,
                cdpFields,
                connections);
    }

    public enum Channel {
        EMAIL,
        ZNS
    }

    public record Connection(
            long id, Channel channel, String code, String name, String provider, String status) {}

    public record TemplateVariable(
            String name, long fieldId, String fieldKey, CdpField.Type type, boolean required) {}

    public record SendTemplate(
            long id,
            String description,
            String title,
            long connectorId,
            int version,
            String providerTemplateCode,
            List<TemplateVariable> variables) {
        public SendTemplate {
            variables = List.copyOf(variables);
        }

        public List<String> requiredParameters() {
            return variables.stream()
                    .filter(TemplateVariable::required)
                    .map(TemplateVariable::name)
                    .toList();
        }
    }

    public record Resource(long id, String description) {}
}
