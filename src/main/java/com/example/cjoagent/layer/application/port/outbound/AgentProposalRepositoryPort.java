package com.example.cjoagent.layer.application.port.outbound;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.example.cjoagent.layer.domain.model.AgentProposal;
import com.example.cjoagent.layer.domain.model.PageQuery;
import com.example.cjoagent.layer.domain.model.PageResult;
import com.fasterxml.jackson.databind.JsonNode;

public interface AgentProposalRepositoryPort {
    List<AgentProposal.Summary> listByConversation(UUID conversationId, int offset, int limit);

    PageResult<AgentProposal.Entry> search(PageQuery page, AgentProposal.Filter filter);

    Map<AgentProposal.Status, Long> countByStatus(String text, AgentProposal.Filter filter);

    AgentProposal createProposal(AgentProposal.Draft draft, UUID requestId, String toolCallId);

    Optional<AgentProposal> findProposal(UUID id);

    Optional<AgentProposal> findByOrigin(UUID conversationId, UUID requestId, String toolCallId);

    Optional<AgentProposal> lockProposal(UUID id);

    boolean markProposalRejected(UUID id);

    boolean updateProposalPayload(UUID id, long revision, JsonNode payload);

    boolean markProposalApplied(UUID id, UUID journeyId, long revision);
}
