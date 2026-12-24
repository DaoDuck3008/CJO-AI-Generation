package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request;

public record ExecuteJourneyRequest(
        com.example.cjoagent.layer.domain.model.JourneyManualExecution.Action action,
        java.time.Instant scheduledAt) {}
