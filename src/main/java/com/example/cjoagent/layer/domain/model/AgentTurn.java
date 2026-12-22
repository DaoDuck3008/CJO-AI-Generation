package com.example.cjoagent.layer.domain.model;

import java.time.Instant;
import java.util.UUID;

public record AgentTurn(
        UUID conversationId,
        UUID requestId,
        UUID userMessageId,
        long userSequence,
        UUID pageJourneyId,
        UUID pageProposalId,
        Status status,
        UUID assistantMessageId,
        String errorCode,
        Instant updatedAt) {
    public enum Status {
        PROCESSING,
        COMPLETED,
        FAILED
    }

    public record Claim(AgentTurn turn, UUID token, int attemptNo) {}
}
