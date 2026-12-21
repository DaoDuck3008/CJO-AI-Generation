package com.example.cjoagent.layer.application.port.outbound;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.example.cjoagent.layer.domain.model.AgentConversation;
import com.example.cjoagent.layer.domain.model.AgentMessage;
import com.example.cjoagent.layer.domain.model.AgentProposal;

public interface AgentRepositoryPort {
    AgentConversation createConversation(String title);

    Optional<AgentConversation> findConversation(UUID id);

    boolean lockConversation(UUID id);

    List<AgentConversation> listConversations(int offset, int limit);

    List<AgentMessage> listMessages(UUID conversationId, long afterSequence, int limit);

    Optional<AgentMessage> findMessage(UUID id);

    List<AgentMessage> listVisibleMessages(UUID conversationId, long afterSequence, int limit);

    List<AgentMessage> recentMessages(UUID conversationId, int limit);

    AgentMessage appendMessage(UUID conversationId, AgentMessage.Entry entry);

    AgentProposal createProposal(AgentProposal.Draft draft);

    Optional<AgentProposal> findProposal(UUID id);

    Optional<AgentProposal> lockProposal(UUID id);

    boolean markProposalApplied(UUID id, UUID journeyId);
}
