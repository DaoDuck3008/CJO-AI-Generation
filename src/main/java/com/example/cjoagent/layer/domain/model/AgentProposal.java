package com.example.cjoagent.layer.domain.model;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;

public record AgentProposal(
        UUID id,
        UUID conversationId,
        UUID journeyId,
        UUID campaignId,
        Long baseRevision,
        Kind kind,
        JsonNode payload,
        Status status,
        Instant createdAt,
        Instant appliedAt,
        UUID appliedJourneyId,
        Long appliedRevision) {
    public record Summary(
            UUID id,
            String name,
            String campaignName,
            Kind kind,
            Status status,
            int warningCount,
            Instant createdAt) {}

    public enum Kind {
        CREATE,
        UPDATE
    }

    public enum Status {
        PENDING,
        APPLIED,
        REJECTED
    }

    public record Draft(
            UUID conversationId,
            UUID journeyId,
            UUID campaignId,
            Long baseRevision,
            Kind kind,
            JsonNode payload) {}
}
