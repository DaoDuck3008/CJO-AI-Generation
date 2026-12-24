package com.example.cjoagent.layer.application.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.example.cjoagent.layer.application.agent.tool.AgentToolRegistry;
import com.example.cjoagent.layer.application.port.outbound.AgentModelPort;
import com.example.cjoagent.layer.application.port.outbound.AgentModelPort.ModelFailure;
import com.example.cjoagent.layer.application.port.outbound.AgentRepositoryPort;
import com.example.cjoagent.layer.application.port.outbound.AgentTurnRepositoryPort;
import com.example.cjoagent.layer.domain.model.AgentMessage;
import com.example.cjoagent.layer.domain.model.AgentMessage.Entry;
import com.example.cjoagent.layer.domain.model.AgentMessage.Role;
import com.example.cjoagent.layer.domain.model.AgentModelCall;
import com.example.cjoagent.layer.domain.model.AgentTurn.Claim;
import com.example.cjoagent.layer.domain.model.JourneyGraph;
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
    private static final int MAX_CALLS_IN_REPLY = 32;
    private static final List<Duration> MODEL_RETRY_DELAYS =
            List.of(Duration.ofSeconds(2), Duration.ofSeconds(5));
    private static final DateTimeFormatter CURRENT_TIME =
            DateTimeFormatter.ofPattern("EEEE, yyyy-MM-dd'T'HH:mmxxx", Locale.forLanguageTag("vi"))
                    .withZone(ZoneId.of(JourneyGraph.DEFAULT_TIME_ZONE));
    private static final int MAX_TOOL_RESULT = 24_000;
    private static final int MAX_PROPOSAL_RESULT = 65_536;
    private static final int MAX_HISTORY = 120_000;
    private static final int RECENT_MESSAGES = 150;

    private final AgentRepositoryPort conversations;
    private final AgentTurnRepositoryPort turns;
    private final AgentModelPort model;
    private final AgentToolRegistry tools;
    private final ObjectMapper json;
    private final TransactionTemplate transaction;
    private final Clock clock;

    /** Xử lý lượt vừa được người dùng gửi, bên ngoài giao dịch MySQL. */
    public void processTurn(UUID conversationId, UUID requestId) {
        turns.claim(conversationId, requestId).ifPresent(this::process);
    }

    private void process(Claim claim) {
        var turn = claim.turn();
        long started = System.nanoTime();
        // Một mốc cho cả lượt để các vòng gọi model thấy cùng thời điểm.
        var now = clock.instant();
        try {
            for (int round = 0; round < MAX_ROUNDS; round++) {
                // lấy lịch sử conversation
                // gọi AI model, model tự nạp thêm system prompt và tools
                var reply = callModel(claim, history(claim, now), round + 1);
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
            String code =
                    switch (ex) {
                        case TurnFailure failure -> failure.code;
                        case ModelFailure failure -> failure.code();
                        default -> "AGENT_TURN_FAILED";
                    };
            // Lỗi ngoài dự kiến chỉ lưu tên loại, nội dung đầy đủ nằm trong log.
            String detail =
                    ex instanceof TurnFailure || ex instanceof ModelFailure
                            ? ex.getMessage()
                            : ex.getClass().getSimpleName();
            turns.fail(claim, code, detail);
            if ("AGENT_TURN_FAILED".equals(code)) {
                log.error(
                        "Agent turn failed request={} conversation={} code={}",
                        turn.requestId(),
                        turn.conversationId(),
                        code,
                        ex);
            } else {
                log.warn(
                        "Agent turn failed request={} conversation={} code={} detail={}",
                        turn.requestId(),
                        turn.conversationId(),
                        code,
                        ex.getMessage());
            }
        } finally {
            log.info(
                    "Agent turn stopped request={} conversation={} durationMs={}",
                    turn.requestId(),
                    turn.conversationId(),
                    (System.nanoTime() - started) / 1_000_000);
        }
    }

    /** Gọi model và thử lại lỗi tạm thời. Gia hạn quyền xử lý trước mỗi lần gọi. */
    private AgentModelPort.Reply callModel(Claim claim, List<JsonNode> history, int round) {
        for (int attempt = 0; ; attempt++) {
            requireOwnership(claim);
            var startedAt = clock.instant();
            long started = System.nanoTime();
            try {
                var reply = model.complete(history);
                record(claim, round, attempt + 1, startedAt, started, reply, null);
                return reply;
            } catch (ModelFailure ex) {
                record(claim, round, attempt + 1, startedAt, started, null, ex);
                if (!ex.retryable() || attempt == MODEL_RETRY_DELAYS.size()) {
                    throw ex;
                }
                log.warn(
                        "Agent model retry request={} conversation={} attempt={} code={} detail={}",
                        claim.turn().requestId(),
                        claim.turn().conversationId(),
                        attempt + 1,
                        ex.code(),
                        ex.getMessage());
                try {
                    Thread.sleep(MODEL_RETRY_DELAYS.get(attempt));
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw ex;
                }
            }
        }
    }

    /** Lưu token hoặc lỗi của lần gọi. Lỗi khi ghi nhận không làm hỏng câu trả lời. */
    private void record(
            Claim claim,
            int round,
            int tryNo,
            Instant startedAt,
            long started,
            AgentModelPort.Reply reply,
            ModelFailure failure) {
        long duration = (System.nanoTime() - started) / 1_000_000;
        var usage = reply == null ? null : reply.usage();
        try {
            turns.recordModelCall(
                    claim,
                    new AgentModelCall(
                            round,
                            tryNo,
                            model.model(),
                            reply == null ? null : reply.finishReason(),
                            tokens(usage, "/prompt_tokens"),
                            tokens(usage, "/prompt_cache_hit_tokens"),
                            tokens(usage, "/completion_tokens"),
                            duration,
                            failure == null ? null : failure.httpStatus(),
                            failure == null ? null : failure.code(),
                            failure == null ? null : failure.getMessage(),
                            startedAt));
        } catch (RuntimeException ex) {
            log.error(
                    "Agent model call not recorded request={} conversation={} round={}",
                    claim.turn().requestId(),
                    claim.turn().conversationId(),
                    round,
                    ex);
        }
    }

    private static Long tokens(JsonNode usage, String path) {
        var value = usage == null ? null : usage.at(path);
        return value == null || !value.isIntegralNumber() ? null : value.longValue();
    }

    private List<Entry> runTools(Claim claim, JsonNode calls, JsonNode content) {
        if (!calls.isArray() || calls.isEmpty() || calls.size() > MAX_CALLS_IN_REPLY) {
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
        int executed = 0;
        for (var call : calls) {
            // Mỗi lời gọi vẫn cần một kết quả để lịch sử hợp lệ, model gọi lại phần còn thiếu.
            if (executed++ >= MAX_CALLS_PER_ROUND) {
                entries.add(
                        new Entry(
                                Role.TOOL,
                                """
                                {"ok":false,"error":{"code":"TOO_MANY_CALLS","message":"Chưa chạy. Mỗi lần gọi tối đa 4 công cụ, hãy gọi lại ở lượt sau."}}
                                """
                                        .strip(),
                                null,
                                call.path("id").textValue()));
                continue;
            }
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
            // Sơ đồ đề xuất cần trả đủ thì mới sửa được, nên có giới hạn riêng.
            int limit = "get_proposal".equals(name) ? MAX_PROPOSAL_RESULT : MAX_TOOL_RESULT;
            if (serialized.length() > limit) {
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

    private List<JsonNode> history(Claim claim, Instant now) {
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
                                                    turn.pageJourneyId(),
                                                    turn.pageProposalId(),
                                                    now))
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

    private JsonNode modelMessage(
            AgentMessage message,
            UUID userId,
            UUID pageJourneyId,
            UUID pageProposalId,
            Instant now) {
        var node =
                json.createObjectNode()
                        .put("role", message.role().name().toLowerCase(java.util.Locale.ROOT));
        String content = message.content();
        if (message.id().equals(userId)) {
            content += "\n\n[Thời điểm hiện tại: " + CURRENT_TIME.format(now) + "]";
        }
        if (pageJourneyId != null && message.id().equals(userId)) {
            content +=
                    "\n\n[Ngữ cảnh trang hiện tại, chỉ dùng làm gợi ý: Journey "
                            + pageJourneyId
                            + "]";
        }
        if (pageProposalId != null && message.id().equals(userId)) {
            content +=
                    "\n\n[Người dùng đang mở đề xuất "
                            + pageProposalId
                            + ", “đề xuất này” là đề xuất đó]";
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
