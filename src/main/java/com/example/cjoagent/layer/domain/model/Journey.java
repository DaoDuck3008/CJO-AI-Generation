package com.example.cjoagent.layer.domain.model;

import java.time.Instant;
import java.util.UUID;

public record Journey(
        UUID id,
        UUID campaignId,
        String name,
        String status,
        boolean hasDraft,
        boolean hasPublished,
        long draftRevision,
        Instant createdAt,
        Instant updatedAt,
        Instant publishedAt) {
    public record Draft(UUID journeyId, long revision, JourneyGraph graph, Instant updatedAt) {}
}
