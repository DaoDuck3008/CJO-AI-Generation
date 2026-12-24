package com.example.cjoagent.layer.application.service;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.cjoagent.layer.application.exception.AgentRequestException;
import com.example.cjoagent.layer.application.exception.AgentRequestException.Kind;
import com.example.cjoagent.layer.application.port.outbound.AgentRepositoryPort;
import com.example.cjoagent.layer.application.port.outbound.AgentTurnRepositoryPort;
import com.example.cjoagent.layer.domain.model.AgentConversation;
import com.example.cjoagent.layer.domain.model.AgentMessage;
import com.example.cjoagent.layer.domain.model.AgentTurn;
import com.example.cjoagent.layer.domain.model.AgentTurn.Status;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AgentConversationService {
    private final AgentRepositoryPort conversations;
    private final AgentTurnRepositoryPort turns;
    private final ApplicationEventPublisher events;

    public record TurnSubmitted(UUID conversationId, UUID requestId) {}

    public record ConversationPage(List<AgentConversation> items, Long nextOffset) {}

    public record MessagePage(List<VisibleMessage> items, Long nextSequence) {}

    public record VisibleMessage(
            UUID id, long sequenceNo, AgentMessage.Role role, String content, Instant createdAt) {
        static VisibleMessage from(AgentMessage message) {
            return new VisibleMessage(
                    message.id(),
                    message.sequenceNo(),
                    message.role(),
                    message.content(),
                    message.createdAt());
        }
    }

    public record TurnView(
            UUID requestId,
            Status status,
            UUID userMessageId,
            VisibleMessage assistantMessage,
            String errorCode,
            Instant updatedAt) {}

    /** Tạo phiên chat có tiêu đề tùy chọn. */
    public AgentConversation create(String title) {
        return conversations.createConversation(
                title == null || title.isBlank() ? null : title.strip());
    }

    /** Liệt kê hội thoại gần đây theo trang. */
    public ConversationPage list(int offset, int limit) {
        var rows = conversations.listConversations(offset, limit + 1);
        return new ConversationPage(
                rows.stream().limit(limit).toList(),
                rows.size() > limit ? (long) offset + limit : null);
    }

    /** Trả tin cho UI theo thứ tự, giữ message công cụ trong lịch sử nội bộ. */
    public MessagePage messages(UUID conversationId, long afterSequence, int limit) {
        requireConversation(conversationId);
        var rows = conversations.listVisibleMessages(conversationId, afterSequence, limit + 1);
        var items = rows.stream().limit(limit).map(VisibleMessage::from).toList();
        return new MessagePage(items, rows.size() > limit ? items.getLast().sequenceNo() : null);
    }

    /** Ghi một tin người dùng và lượt xử lý trong cùng giao dịch. */
    @Transactional
    public TurnView submit(
            UUID conversationId,
            UUID requestId,
            String content,
            UUID pageJourneyId,
            UUID pageProposalId) {
        // khóa hội thoại trong MySQL
        lockConversation(conversationId);
        turns.latest(conversationId)
                .ifPresent(turn -> turns.failInterrupted(conversationId, turn.requestId()));

        // nếu tìm thấy thì trả turn mới nhất luôn
        var existing = turns.find(conversationId, requestId);
        if (existing.isPresent()) {
            var turn = existing.get();
            var user = conversations.findMessage(turn.userMessageId()).orElseThrow();
            if (!user.content().equals(content.strip())
                    || !Objects.equals(turn.pageJourneyId(), pageJourneyId)
                    || !Objects.equals(turn.pageProposalId(), pageProposalId)) {
                throw new AgentRequestException(
                        Kind.CONFLICT,
                        "AGENT_REQUEST_ID_REUSED",
                        "Mã yêu cầu đã dùng cho nội dung hoặc ngữ cảnh khác.");
            }
            return view(turn);
        }

        // Nếu đang được xử lý trước đó rồi thì chờ
        if (turns.latest(conversationId)
                .filter(turn -> turn.status() == Status.PROCESSING)
                .isPresent()) {
            throw new AgentRequestException(
                    Kind.CONFLICT, "AGENT_TURN_IN_PROGRESS", "Hội thoại đang có lượt xử lý.");
        }

        // Turn này mới thì thêm message vào CSDL rồi tạo mới turn rồi trả về kết quả turn đó luôn
        var user =
                conversations.appendMessage(
                        conversationId,
                        new AgentMessage.Entry(
                                AgentMessage.Role.USER, content.strip(), null, null));
        var turn =
                turns.insert(
                        conversationId,
                        requestId,
                        user.id(),
                        user.sequenceNo(),
                        pageJourneyId,
                        pageProposalId);
        events.publishEvent(new TurnSubmitted(conversationId, requestId));
        return view(turn);
    }

    /** Đọc trạng thái lượt bằng ID đã trả khi gửi tin. */
    public TurnView turn(UUID conversationId, UUID requestId) {
        turns.failInterrupted(conversationId, requestId);
        return view(findTurn(conversationId, requestId));
    }

    /** Phục hồi ID polling khi người dùng mở lại hội thoại. */
    public Optional<TurnView> latest(UUID conversationId) {
        requireConversation(conversationId);
        turns.latest(conversationId)
                .ifPresent(turn -> turns.failInterrupted(conversationId, turn.requestId()));
        return turns.latest(conversationId).map(this::view);
    }

    /** Xếp lại lượt thất bại gần nhất và tái sử dụng tin người dùng đã lưu. */
    @Transactional
    public TurnView retry(UUID conversationId, UUID requestId) {
        lockConversation(conversationId);
        var turn = findTurn(conversationId, requestId);
        if (turn.status() == Status.COMPLETED) {
            return view(turn);
        }
        if (!turns.latest(conversationId).orElseThrow().requestId().equals(requestId)) {
            throw new AgentRequestException(
                    Kind.CONFLICT,
                    "AGENT_TURN_NOT_LATEST",
                    "Chỉ có thể thử lại lượt gần nhất của hội thoại.");
        }
        turns.retry(turn);
        events.publishEvent(new TurnSubmitted(conversationId, requestId));
        return view(findTurn(conversationId, requestId));
    }

    private AgentTurn findTurn(UUID conversationId, UUID requestId) {
        return turns.find(conversationId, requestId)
                .orElseThrow(
                        () ->
                                new AgentRequestException(
                                        Kind.NOT_FOUND,
                                        "AGENT_TURN_NOT_FOUND",
                                        "Không tìm thấy lượt chat."));
    }

    private void requireConversation(UUID id) {
        if (conversations.findConversation(id).isEmpty()) {
            throw missingConversation();
        }
    }

    private void lockConversation(UUID id) {
        if (!conversations.lockConversation(id)) {
            throw missingConversation();
        }
    }

    private AgentRequestException missingConversation() {
        return new AgentRequestException(
                Kind.NOT_FOUND, "AGENT_CONVERSATION_NOT_FOUND", "Không tìm thấy hội thoại.");
    }

    private TurnView view(AgentTurn turn) {
        VisibleMessage assistant =
                turn.assistantMessageId() == null
                        ? null
                        : conversations
                                .findMessage(turn.assistantMessageId())
                                .map(VisibleMessage::from)
                                .orElseThrow();
        return new TurnView(
                turn.requestId(),
                turn.status(),
                turn.userMessageId(),
                assistant,
                turn.errorCode(),
                turn.updatedAt());
    }
}
