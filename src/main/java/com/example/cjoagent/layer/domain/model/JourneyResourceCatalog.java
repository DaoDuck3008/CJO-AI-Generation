package com.example.cjoagent.layer.domain.model;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public record JourneyResourceCatalog(
        UUID activationTypeId,
        EmailChannel emailChannel,
        Map<String, Resource> segments,
        Map<String, Resource> templates,
        ZnsChannel znsChannel,
        Map<String, ZnsTemplate> znsTemplates,
        Map<String, Resource> cdpFields
) {
    public JourneyResourceCatalog {
        znsTemplates = znsTemplates == null ? Map.of() : Map.copyOf(znsTemplates);
        cdpFields = cdpFields == null ? Map.of() : Map.copyOf(cdpFields);
    }

    public JourneyResourceCatalog withSegments(Map<String, Resource> selectedSegments) {
        return new JourneyResourceCatalog(activationTypeId, emailChannel, Map.copyOf(selectedSegments), templates,
                znsChannel, znsTemplates, cdpFields);
    }

    public record EmailChannel(UUID connectorId, UUID credentialId, String type, String senderEmail) {}

    public record ZnsChannel(UUID connectorId, UUID credentialId, String type) {}

    public record ZnsTemplate(String id, String description, List<String> requiredParameters) {}

    public record Resource(UUID id, String description) {}
}
