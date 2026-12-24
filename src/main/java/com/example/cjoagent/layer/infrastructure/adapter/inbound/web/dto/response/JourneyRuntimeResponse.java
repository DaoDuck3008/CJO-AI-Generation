package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.response;

import java.util.UUID;

public record JourneyRuntimeResponse(
        UUID publicationId,
        long runtimeRevision,
        String status,
        java.util.List<String> availableActions,
        boolean simulation) {}
