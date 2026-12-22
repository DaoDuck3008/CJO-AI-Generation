package com.example.cjoagent.layer.application.port.outbound;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.example.cjoagent.layer.domain.model.AgentProposal;

public interface AgentProposalRepositoryPort {
    List<AgentProposal.Summary> listByConversation(UUID conversationId, int offset, int limit);

    AgentProposal createProposal(AgentProposal.Draft draft, UUID requestId, String toolCallId);

    Optional<AgentProposal> findProposal(UUID id);

    Optional<AgentProposal> findByOrigin(UUID conversationId, UUID requestId, String toolCallId);

    Optional<AgentProposal> lockProposal(UUID id);

    boolean markProposalApplied(UUID id, UUID journeyId, long revision);
}
