package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request;

import java.util.UUID;

import com.example.cjoagent.layer.application.service.JourneyRuntimeControlService;

public record RuntimeActionRequest(
        UUID publicationId,
        Long expectedRuntimeRevision,
        JourneyRuntimeControlService.Action action) {}
