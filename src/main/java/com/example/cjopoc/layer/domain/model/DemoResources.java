package com.example.cjopoc.layer.domain.model;

import java.util.Map;
import java.util.UUID;

public record DemoResources(
        UUID activationTypeId,
        EmailChannel emailChannel,
        Map<String, Resource> segments,
        Map<String, Resource> templates
) {
    public record EmailChannel(UUID connectorId, UUID credentialId, String type, String senderEmail) {}

    public record Resource(UUID id, String description) {}
}
