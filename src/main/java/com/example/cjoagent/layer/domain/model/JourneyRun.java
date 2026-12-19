package com.example.cjoagent.layer.domain.model;

import java.time.Instant;
import java.util.UUID;

public record JourneyRun(
        UUID id, UUID journeyId, UUID publicationId, Instant scheduledAt, long evaluationNo) {}
