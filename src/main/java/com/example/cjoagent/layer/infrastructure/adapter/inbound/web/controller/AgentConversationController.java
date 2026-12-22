package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller;

import java.net.URI;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.cjoagent.layer.application.agent.AgentConversationService;
import com.example.cjoagent.layer.application.agent.AgentConversationService.ConversationPage;
import com.example.cjoagent.layer.application.agent.AgentConversationService.MessagePage;
import com.example.cjoagent.layer.application.agent.AgentConversationService.TurnView;
import com.example.cjoagent.layer.application.agent.AgentProposalService;
import com.example.cjoagent.layer.domain.model.AgentConversation;
import com.example.cjoagent.layer.domain.model.AgentTurn.Status;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/agent/conversations")
@RequiredArgsConstructor
public class AgentConversationController {
    private final AgentConversationService conversations;
    private final AgentProposalService proposals;

    /** Liệt kê đề xuất gắn với hội thoại để hiển thị trong chat. */
    @GetMapping("/{id}/proposals")
    public AgentProposalService.ProposalPage proposals(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "0") @Min(0) int offset,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return proposals.list(id, offset, limit);
    }

    /** Tạo phiên chat để các lượt tiếp theo dùng chung lịch sử. */
    @PostMapping
    public ResponseEntity<AgentConversation> create(
            @RequestBody(required = false) @Valid CreateRequest body) {
        var conversation = conversations.create(body == null ? null : body.title());
        return ResponseEntity.status(201).body(conversation);
    }

    /** Liệt kê các phiên theo hoạt động gần nhất. */
    @GetMapping
    public ConversationPage list(
            @RequestParam(defaultValue = "0") @Min(0) int offset,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int limit) {
        return conversations.list(offset, limit);
    }

    /** Đọc các tin hiển thị sau sequence đã tải. */
    @GetMapping("/{id}/messages")
    public MessagePage messages(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "0") @Min(0) long afterSequence,
            @RequestParam(defaultValue = "50") @Min(1) @Max(100) int limit) {
        return conversations.messages(id, afterSequence, limit);
    }

    /** Lưu tin và trả đường dẫn theo dõi lượt xử lý. */
    @PostMapping("/{id}/messages")
    public ResponseEntity<TurnView> submit(
            @PathVariable UUID id, @RequestBody @Valid SubmitRequest body) {
        var page = body.pageContext() == null ? new PageContext(null, null) : body.pageContext();
        return accepted(
                id,
                conversations.submit(
                        id, body.requestId(), body.content(), page.journeyId(), page.proposalId()));
    }

    /** Lấy trạng thái của lượt hoặc câu trả lời khi đã hoàn tất. */
    @GetMapping("/{id}/turns/{requestId}")
    public TurnView turn(@PathVariable UUID id, @PathVariable UUID requestId) {
        return conversations.turn(id, requestId);
    }

    /** Tìm lượt gần nhất để tiếp tục polling sau khi mở lại trang. */
    @GetMapping("/{id}/turns")
    public ResponseEntity<TurnView> latest(@PathVariable UUID id) {
        return conversations
                .latest(id)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    /** Thử lại lượt gần nhất đã lỗi mà không tạo tin người dùng mới. */
    @PostMapping("/{id}/turns/{requestId}/retry")
    public ResponseEntity<TurnView> retry(@PathVariable UUID id, @PathVariable UUID requestId) {
        return accepted(id, conversations.retry(id, requestId));
    }

    private ResponseEntity<TurnView> accepted(UUID id, TurnView view) {
        if (view.status() != Status.PROCESSING) {
            return ResponseEntity.ok(view);
        }
        return ResponseEntity.accepted()
                .location(
                        URI.create(
                                "/api/v1/agent/conversations/" + id + "/turns/" + view.requestId()))
                .body(view);
    }

    public record CreateRequest(@Size(max = 255) String title) {}

    public record SubmitRequest(
            @NotNull UUID requestId,
            @NotBlank @Size(max = 8000) String content,
            PageContext pageContext) {}

    public record PageContext(UUID journeyId, UUID proposalId) {}
}
