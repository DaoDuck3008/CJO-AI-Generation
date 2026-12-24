package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.response;

import java.util.List;

import com.example.cjoagent.layer.domain.model.Journey;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation.Issue;

public record CreatedJourneyResponse(
        Journey journey, JourneyDraftResponse draft, List<Issue> issues) {}
