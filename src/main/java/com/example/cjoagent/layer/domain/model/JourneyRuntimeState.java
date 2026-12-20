package com.example.cjoagent.layer.domain.model;

import java.util.List;
import java.util.UUID;

public record JourneyRuntimeState(
        UUID publicationId, long runtimeRevision, String status, List<String> availableActions) {}
