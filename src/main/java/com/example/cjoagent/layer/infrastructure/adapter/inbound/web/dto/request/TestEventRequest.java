package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request;

import java.util.UUID;

public record TestEventRequest(
        UUID enrollmentId, UUID operationId, String eventType, String sourceEventId) {}
