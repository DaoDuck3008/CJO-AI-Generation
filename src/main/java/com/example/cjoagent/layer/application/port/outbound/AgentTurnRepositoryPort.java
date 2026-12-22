package com.example.cjoagent.layer.application.port.outbound;

import java.util.Optional;
import java.util.UUID;

import com.example.cjoagent.layer.domain.model.AgentModelCall;
import com.example.cjoagent.layer.domain.model.AgentTurn;

public interface AgentTurnRepositoryPort {
    Optional<AgentTurn> find(UUID conversationId, UUID requestId);

    Optional<AgentTurn> latest(UUID conversationId);

    AgentTurn insert(
            UUID conversationId,
            UUID requestId,
            UUID messageId,
            long sequence,
            UUID pageJourneyId,
            UUID pageProposalId);

    Optional<AgentTurn.Claim> claim(UUID conversationId, UUID requestId);

    void failInterrupted(UUID conversationId, UUID requestId);

    boolean renew(AgentTurn.Claim claim);

    boolean complete(AgentTurn.Claim claim, UUID assistantMessageId);

    void fail(AgentTurn.Claim claim, String code, String detail);

    void recordModelCall(AgentTurn.Claim claim, AgentModelCall call);

    boolean retry(AgentTurn turn);
}
