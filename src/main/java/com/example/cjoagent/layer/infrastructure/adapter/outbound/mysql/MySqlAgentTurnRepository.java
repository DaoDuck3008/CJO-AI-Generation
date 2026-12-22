package com.example.cjoagent.layer.infrastructure.adapter.outbound.mysql;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.example.cjoagent.layer.application.port.outbound.AgentTurnRepositoryPort;
import com.example.cjoagent.layer.domain.model.AgentModelCall;
import com.example.cjoagent.layer.domain.model.AgentTurn;

import lombok.RequiredArgsConstructor;

@Repository
@DependsOnDatabaseInitialization
@RequiredArgsConstructor
public class MySqlAgentTurnRepository implements AgentTurnRepositoryPort {
    private static final String OWNED =
            """
             WHERE conversation_id = ? AND request_id = ? AND claim_token = ?
                 AND status = 'PROCESSING' AND lease_until > ?
            """;
    private static final Duration LEASE = Duration.ofSeconds(180);
    private final JdbcTemplate jdbc;
    private final Clock clock;

    @Override
    public Optional<AgentTurn> find(UUID conversationId, UUID requestId) {
        return jdbc
                .query(
                        "SELECT * FROM agent_turns WHERE conversation_id = ? AND request_id = ?",
                        this::read,
                        conversationId.toString(),
                        requestId.toString())
                .stream()
                .findFirst();
    }

    @Override
    public Optional<AgentTurn> latest(UUID conversationId) {
        return jdbc
                .query(
                        """
                        SELECT * FROM agent_turns WHERE conversation_id = ? ORDER BY user_sequence DESC LIMIT 1
                        """,
                        this::read,
                        conversationId.toString())
                .stream()
                .findFirst();
    }

    /** Ghi lượt chờ xử lý cùng giao dịch lưu tin người dùng. */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public AgentTurn insert(
            UUID conversationId,
            UUID requestId,
            UUID messageId,
            long sequence,
            UUID pageJourneyId,
            UUID pageProposalId) {
        var now = now();
        jdbc.update(
                """
                INSERT INTO agent_turns
                    (conversation_id, request_id, user_message_id, user_sequence, page_journey_id, page_proposal_id, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 'PROCESSING', ?, ?)
                """,
                conversationId.toString(),
                requestId.toString(),
                messageId.toString(),
                sequence,
                pageJourneyId == null ? null : pageJourneyId.toString(),
                pageProposalId == null ? null : pageProposalId.toString(),
                now,
                now);
        return find(conversationId, requestId).orElseThrow();
    }

    /** Nhận đúng lượt vừa được gửi, không tiếp quản lượt đã hết hạn. */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<AgentTurn.Claim> claim(UUID conversationId, UUID requestId) {
        var next =
                jdbc
                        .query(
                                """
                                SELECT * FROM agent_turns WHERE conversation_id = ? AND request_id = ?
                                    AND status = 'PROCESSING' AND claim_token IS NULL
                                FOR UPDATE
                                """,
                                this::read,
                                conversationId.toString(),
                                requestId.toString())
                        .stream()
                        .findFirst();
        return next.map(
                turn -> {
                    UUID token = UUID.randomUUID();
                    jdbc.update(
                            """
                            UPDATE agent_turns SET claim_token = ?, attempt_count = attempt_count + 1,
                                lease_until = ?, updated_at = ?
                            WHERE conversation_id = ? AND request_id = ?
                            """,
                            token.toString(),
                            leaseEnd(),
                            now(),
                            turn.conversationId().toString(),
                            turn.requestId().toString());
                    int attempt =
                            jdbc.queryForObject(
                                    """
                                    SELECT attempt_count FROM agent_turns WHERE conversation_id = ? AND request_id = ?
                                    """,
                                    Integer.class,
                                    turn.conversationId().toString(),
                                    turn.requestId().toString());
                    return new AgentTurn.Claim(turn, token, attempt);
                });
    }

    /** Đánh dấu lượt gián đoạn khi người dùng kiểm tra lại sau khi lease hết. */
    @Override
    public void failInterrupted(UUID conversationId, UUID requestId) {
        var now = clock.instant();
        jdbc.update(
                """
                UPDATE agent_turns SET status = 'FAILED', error_code = 'AGENT_TURN_INTERRUPTED',
                    error_detail = 'AGENT_TURN_INTERRUPTED: Lượt mất quyền xử lý trước khi hoàn tất.',
                    claim_token = NULL, lease_until = NULL, updated_at = ?
                WHERE conversation_id = ? AND request_id = ? AND status = 'PROCESSING'
                    AND ((lease_until IS NOT NULL AND lease_until <= ?)
                        OR (claim_token IS NULL AND updated_at < ?))
                """,
                Timestamp.from(now),
                conversationId.toString(),
                requestId.toString(),
                Timestamp.from(now),
                Timestamp.from(now.minus(LEASE)));
    }

    @Override
    public boolean renew(AgentTurn.Claim claim) {
        return updateOwned(
                        """
                        UPDATE agent_turns SET lease_until = ?, updated_at = ?
                        """,
                        claim,
                        leaseEnd(),
                        now())
                == 1;
    }

    /** Hoàn tất lượt trong giao dịch lưu câu trả lời. */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean complete(AgentTurn.Claim claim, UUID assistantMessageId) {
        return updateOwned(
                        """
                        UPDATE agent_turns SET status = 'COMPLETED', assistant_message_id = ?, updated_at = ?,
                            claim_token = NULL, lease_until = NULL
                        """,
                        claim,
                        assistantMessageId.toString(),
                        now())
                == 1;
    }

    @Override
    public void fail(AgentTurn.Claim claim, String code, String detail) {
        updateOwned(
                """
                UPDATE agent_turns SET status = 'FAILED', error_code = ?, error_detail = ?, updated_at = ?,
                    claim_token = NULL, lease_until = NULL
                """,
                claim,
                code,
                limit(detail == null ? code : code + ": " + detail),
                now());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean retry(AgentTurn turn) {
        return jdbc.update(
                        """
                        UPDATE agent_turns SET status = 'PROCESSING', error_code = NULL,
                            claim_token = NULL, lease_until = NULL, updated_at = ?
                        WHERE conversation_id = ? AND request_id = ? AND status IN ('FAILED', 'PROCESSING')
                        """,
                        now(),
                        turn.conversationId().toString(),
                        turn.requestId().toString())
                == 1;
    }

    /** Ghi nhận token hoặc lỗi của một lần gọi model, độc lập với giao dịch lưu câu trả lời. */
    @Override
    public void recordModelCall(AgentTurn.Claim claim, AgentModelCall call) {
        jdbc.update(
                """
                INSERT INTO agent_model_calls
                    (id, conversation_id, request_id, attempt_no, round_no, try_no, model, status, finish_reason,
                     prompt_tokens, cached_prompt_tokens, completion_tokens, duration_ms, http_status,
                     error_code, error_detail, started_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                UUID.randomUUID().toString(),
                claim.turn().conversationId().toString(),
                claim.turn().requestId().toString(),
                claim.attemptNo(),
                call.roundNo(),
                call.tryNo(),
                call.model(),
                call.errorCode() == null ? "SUCCEEDED" : "FAILED",
                call.finishReason(),
                call.promptTokens(),
                call.cachedPromptTokens(),
                call.completionTokens(),
                call.durationMs(),
                call.httpStatus(),
                call.errorCode(),
                limit(call.errorDetail()),
                Timestamp.from(call.startedAt()));
    }

    private static String limit(String text) {
        return text == null || text.length() <= 500 ? text : text.substring(0, 500);
    }

    private Timestamp now() {
        return Timestamp.from(clock.instant());
    }

    private Timestamp leaseEnd() {
        return Timestamp.from(clock.instant().plus(LEASE));
    }

    private int updateOwned(String sql, AgentTurn.Claim claim, Object... values) {
        var args = new java.util.ArrayList<>(java.util.Arrays.asList(values));
        args.add(claim.turn().conversationId().toString());
        args.add(claim.turn().requestId().toString());
        args.add(claim.token().toString());
        args.add(now());
        return jdbc.update(sql + OWNED, args.toArray());
    }

    private AgentTurn read(ResultSet row, int index) throws SQLException {
        return new AgentTurn(
                UUID.fromString(row.getString("conversation_id")),
                UUID.fromString(row.getString("request_id")),
                UUID.fromString(row.getString("user_message_id")),
                row.getLong("user_sequence"),
                readId(row, "page_journey_id"),
                readId(row, "page_proposal_id"),
                AgentTurn.Status.valueOf(row.getString("status")),
                readId(row, "assistant_message_id"),
                row.getString("error_code"),
                row.getTimestamp("updated_at").toInstant());
    }

    private UUID readId(ResultSet row, String column) throws SQLException {
        String value = row.getString(column);
        return value == null ? null : UUID.fromString(value);
    }
}
