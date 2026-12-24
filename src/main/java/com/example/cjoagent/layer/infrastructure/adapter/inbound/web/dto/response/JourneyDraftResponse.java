package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.example.cjoagent.layer.domain.model.JourneyGraphValidation.Issue;

public record JourneyDraftResponse(
        UUID journeyId,
        long revision,
        JourneyGraphResponse graph,
        Instant updatedAt,
        List<Issue> issues) {}
