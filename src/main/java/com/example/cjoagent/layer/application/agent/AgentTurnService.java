package com.example.cjoagent.layer.application.agent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.example.cjoagent.layer.application.agent.tool.AgentToolRegistry;
import com.example.cjoagent.layer.application.port.outbound.AgentModelPort;
import com.example.cjoagent.layer.application.port.outbound.AgentRepositoryPort;
import com.example.cjoagent.layer.application.port.outbound.AgentTurnRepositoryPort;
import com.example.cjoagent.layer.domain.model.AgentMessage;
import com.example.cjoagent.layer.domain.model.AgentMessage.Entry;
import com.example.cjoagent.layer.domain.model.AgentMessage.Role;
import com.example.cjoagent.layer.domain.model.AgentTurn.Claim;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class AgentTurnService {
    // Chỉ có tối ta 8 lần gọi model trong 1 request
    private static final int MAX_ROUNDS = 8;
    private static final int MAX_CALLS_PER_ROUND = 4;
    private static final int MAX_TOOL_RESULT = 24_000;
    private static final int MAX_HISTORY = 120_000;
    private static final int RECENT_MESSAGES = 150;

    private final AgentRepositoryPort conversations;
    private final AgentTurnRepositoryPort turns;
    private final AgentModelPort model;
    private final AgentToolRegistry tools;
    private final ObjectMapper json;
    private final TransactionTemplate transaction;

    /** Xử lý lượt vừa được người dùng gửi, bên ngoài giao dịch MySQL. */
    public void processTurn(UUID conversationId, UUID requestId) {
        turns.claim(conversationId, requestId).ifPresent(this::process);
    }

    private void process(Claim claim) {
        var turn = claim.turn();
        long started = System.nanoTime();
        try {
            for (int round = 0; round < MAX_ROUNDS; round++) {
                requireOwnership(claim);
                // lấy lịch sử conversation
                // gọi AI model, model tự nạp thêm system prompt và tools
                var reply = model.complete(history(claim));
                var message = reply.assistantMessage();
                log.info(
                        "Agent model request={} conversation={} round={} finish={} tokens={}",
                        turn.requestId(),
                        turn.conversationId(),
                        round + 1,
                        reply.finishReason(),
                        reply.usage() == null ? 0 : reply.usage().path("total_tokens").asLong());
                if (message == null
                        || !message.isObject()
                        || !"assistant".equals(message.path("role").asText())
                        || message.toString().length() > MAX_HISTORY) {
                    throw new TurnFailure("AGENT_MODEL_RESPONSE_INVALID");
                }

                // lấy nội dung của AI trả lời
                var content = message.path("content");
                // lấy danh sách tools mà AI yêu cầu backend thực hiện
                var calls = message.path("tool_calls");

                // Nếu như model trả tín hiệu dừng thì đánh dấu agent_turns thành COMPLETED
                if ("stop".equals(reply.finishReason())
                        && (calls.isMissingNode()
                                || calls.isNull()
                                || calls.isArray() && calls.isEmpty())
                        && content.isTextual()
                        && !content.textValue().isBlank()) {
                    persist(
                            claim,
                            List.of(new Entry(Role.ASSISTANT, content.textValue(), null, null)),
                            true);
                    return;
                }
                if ("length".equals(reply.finishReason())) {
                    throw new TurnFailure("AGENT_MODEL_OUTPUT_LIMIT");
                }
                if (!"tool_calls".equals(reply.finishReason())) {
                    throw new TurnFailure("AGENT_MODEL_RESPONSE_INVALID");
                }
                if (round == MAX_ROUNDS - 1) {
                    throw new TurnFailure("AGENT_MODEL_ROUND_LIMIT");
                }

                // Chạy các tool cụ thể
                persist(claim, runTools(claim, calls, content), false);
            }
        } catch (LostClaim ex) {
            log.info(
                    "Agent turn lost lease request={} conversation={}",
                    turn.requestId(),
                    turn.conversationId());
        } catch (RuntimeException ex) {
            String code = ex instanceof TurnFailure failure ? failure.code : "AGENT_TURN_FAILED";
            turns.fail(claim, code);
            log.warn(
                    "Agent turn failed request={} conversation={} code={} errorType={}",
                    turn.requestId(),
                    turn.conversationId(),
                    code,
                    ex.getClass().getSimpleName());
        } finally {
            log.info(
                    "Agent turn stopped request={} conversation={} durationMs={}",
                    turn.requestId(),
                    turn.conversationId(),
                    (System.nanoTime() - started) / 1_000_000);
        }
    }

    private List<Entry> runTools(Claim claim, JsonNode calls, JsonNode content) {
        if (!calls.isArray() || calls.isEmpty() || calls.size() > MAX_CALLS_PER_ROUND) {
            throw new TurnFailure("AGENT_TOOL_CALL_LIMIT");
        }
        Set<String> ids = new HashSet<>();
        // Kiểm tra từng tool AI trả về có hợp lệ không
        for (var call : calls) {
            var id = call.path("id");
            var function = call.path("function");
            if (!id.isTextual()
                    || id.textValue().isBlank()
                    || id.textValue().length() > 255
                    || !ids.add(id.textValue())
                    || !"function".equals(call.path("type").asText())
                    || !function.path("name").isTextual()
                    || !function.path("name").textValue().matches("[A-Za-z0-9_-]{1,64}")
                    || !function.path("arguments").isTextual()) {
                throw new TurnFailure("AGENT_MODEL_RESPONSE_INVALID");
            }
        }
        var entries = new ArrayList<Entry>();
        entries.add(new Entry(Role.ASSISTANT, content.textValue(), calls, null));
        // Xử lý từng tool call một
        for (var call : calls) {
            requireOwnership(claim);
            var function = call.path("function");
            String name = function.path("name").textValue();
            long started = System.nanoTime();
            var result =
                    tools.execute(
                            name,
                            function.path("arguments").textValue(),
                            claim,
                            call.path("id").textValue());
            log.info(
                    "Agent tool request={} tool={} ok={} durationMs={}",
                    claim.turn().requestId(),
                    name,
                    result.path("ok").asBoolean(),
                    (System.nanoTime() - started) / 1_000_000);
            String serialized = result.toString();
            if (serialized.length() > MAX_TOOL_RESULT) {
                serialized =
                        """
                        {"ok":false,"error":{"code":"RESULT_TOO_LARGE","message":"Thu hẹp phạm vi tra cứu."}}
                        """
                                .strip();
            }
            entries.add(new Entry(Role.TOOL, serialized, null, call.path("id").textValue()));
        }
        return entries;
    }

    /** Ghi trọn nhóm assistant/tool hoặc câu trả lời cuối để lịch sử luôn phát lại được. */
    private void persist(Claim claim, List<Entry> entries, boolean finished) {
        transaction.executeWithoutResult(
                status -> {
                    UUID conversation = claim.turn().conversationId();
                    if (!conversations.lockConversation(conversation)) {
                        throw new LostClaim();
                    }
                    requireOwnership(claim);
                    AgentMessage last = null;
                    for (var entry : entries) {
                        last = conversations.appendMessage(conversation, entry);
                    }
                    if (finished && !turns.complete(claim, last.id())) {
                        throw new LostClaim();
                    }
                });
    }

    private void requireOwnership(Claim claim) {
        if (!turns.renew(claim)) {
            throw new LostClaim();
        }
    }

    private List<JsonNode> history(Claim claim) {
        var turn = claim.turn();
        var stored = conversations.recentMessages(turn.conversationId(), RECENT_MESSAGES);
        var history = new ArrayList<JsonNode>();
        int size = 0;
        int end = stored.size();
        while (end > 0) {
            int start = end - 1;
            while (start >= 0 && stored.get(start).role() != Role.USER) {
                start--;
            }
            if (start < 0) {
                break;
            }
            boolean current = stored.get(start).id().equals(turn.userMessageId());
            if (end == stored.size() && !current) {
                throw new TurnFailure("AGENT_CONTEXT_LIMIT");
            }
            List<JsonNode> group =
                    stored.subList(start, end).stream()
                            .map(
                                    message ->
                                            modelMessage(
                                                    message,
                                                    turn.userMessageId(),
                                                    turn.pageJourneyId()))
                            .toList();
            int groupSize = group.stream().mapToInt(message -> message.toString().length()).sum();
            if (size + groupSize > MAX_HISTORY) {
                if (current) {
                    throw new TurnFailure("AGENT_CONTEXT_LIMIT");
                }
                break;
            }
            history.addAll(0, group);
            size += groupSize;
            end = start;
        }
        if (history.isEmpty()) {
            throw new TurnFailure("AGENT_CONTEXT_LIMIT");
        }
        return history;
    }

    private JsonNode modelMessage(AgentMessage message, UUID userId, UUID pageJourneyId) {
        var node =
                json.createObjectNode()
                        .put("role", message.role().name().toLowerCase(java.util.Locale.ROOT));
        String content = message.content();
        if (pageJourneyId != null && message.id().equals(userId)) {
            content +=
                    "\n\n[Ngữ cảnh trang hiện tại, chỉ dùng làm gợi ý: Journey "
                            + pageJourneyId
                            + "]";
        }
        node.put("content", content);
        if (message.toolCalls() != null) {
            node.set("tool_calls", message.toolCalls());
        }
        if (message.toolCallId() != null) {
            node.put("tool_call_id", message.toolCallId());
        }
        return node;
    }

    private static final class LostClaim extends RuntimeException {}

    private static final class TurnFailure extends RuntimeException {
        private final String code;

        private TurnFailure(String code) {
            this.code = code;
        }
    }
}
