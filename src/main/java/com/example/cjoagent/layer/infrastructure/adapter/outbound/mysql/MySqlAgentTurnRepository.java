package com.example.cjoagent.layer.infrastructure.adapter.outbound.mysql;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;

import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.example.cjoagent.layer.application.port.outbound.AgentTurnRepositoryPort;
import com.example.cjoagent.layer.domain.model.AgentTurn;

import lombok.RequiredArgsConstructor;

@Repository
@DependsOnDatabaseInitialization
@RequiredArgsConstructor
public class MySqlAgentTurnRepository implements AgentTurnRepositoryPort {
    private static final String OWNED =
            """
             WHERE conversation_id = ? AND request_id = ? AND claim_token = ?
                 AND status = 'PROCESSING' AND lease_until > CURRENT_TIMESTAMP(6)
            """;
    private final JdbcTemplate jdbc;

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
            UUID pageJourneyId) {
        jdbc.update(
                """
                INSERT INTO agent_turns
                    (conversation_id, request_id, user_message_id, user_sequence, page_journey_id, status)
                VALUES (?, ?, ?, ?, ?, 'PROCESSING')
                """,
                conversationId.toString(),
                requestId.toString(),
                messageId.toString(),
                sequence,
                pageJourneyId == null ? null : pageJourneyId.toString());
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
                            UPDATE agent_turns SET claim_token = ?,
                                lease_until = TIMESTAMPADD(SECOND, 180, CURRENT_TIMESTAMP(6))
                            WHERE conversation_id = ? AND request_id = ?
                            """,
                            token.toString(),
                            turn.conversationId().toString(),
                            turn.requestId().toString());
                    return new AgentTurn.Claim(turn, token);
                });
    }

    /** Đánh dấu lượt gián đoạn khi người dùng kiểm tra lại sau khi lease hết. */
    @Override
    public void failInterrupted(UUID conversationId, UUID requestId) {
        jdbc.update(
                """
                UPDATE agent_turns SET status = 'FAILED', error_code = 'AGENT_TURN_INTERRUPTED',
                    claim_token = NULL, lease_until = NULL
                WHERE conversation_id = ? AND request_id = ? AND status = 'PROCESSING'
                    AND ((lease_until IS NOT NULL AND lease_until <= CURRENT_TIMESTAMP(6))
                        OR (claim_token IS NULL AND updated_at < TIMESTAMPADD(SECOND, -180, CURRENT_TIMESTAMP(6))))
                """,
                conversationId.toString(),
                requestId.toString());
    }

    @Override
    public boolean renew(AgentTurn.Claim claim) {
        return updateOwned(
                        """
                        UPDATE agent_turns SET lease_until = TIMESTAMPADD(SECOND, 180, CURRENT_TIMESTAMP(6))
                        """,
                        claim)
                == 1;
    }

    /** Hoàn tất lượt trong giao dịch lưu câu trả lời. */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean complete(AgentTurn.Claim claim, UUID assistantMessageId) {
        return updateOwned(
                        """
                        UPDATE agent_turns SET status = 'COMPLETED', assistant_message_id = ?,
                            claim_token = NULL, lease_until = NULL
                        """,
                        claim,
                        assistantMessageId.toString())
                == 1;
    }

    @Override
    public void fail(AgentTurn.Claim claim, String code) {
        updateOwned(
                """
                UPDATE agent_turns SET status = 'FAILED', error_code = ?,
                    claim_token = NULL, lease_until = NULL
                """,
                claim,
                code);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean retry(AgentTurn turn) {
        return jdbc.update(
                        """
                        UPDATE agent_turns SET status = 'PROCESSING', error_code = NULL,
                            claim_token = NULL, lease_until = NULL
                        WHERE conversation_id = ? AND request_id = ? AND status IN ('FAILED', 'PROCESSING')
                        """,
                        turn.conversationId().toString(),
                        turn.requestId().toString())
                == 1;
    }

    private int updateOwned(String sql, AgentTurn.Claim claim, Object... values) {
        var args = new java.util.ArrayList<>(java.util.Arrays.asList(values));
        args.add(claim.turn().conversationId().toString());
        args.add(claim.turn().requestId().toString());
        args.add(claim.token().toString());
        return jdbc.update(sql + OWNED, args.toArray());
    }

    private AgentTurn read(ResultSet row, int index) throws SQLException {
        return new AgentTurn(
                UUID.fromString(row.getString("conversation_id")),
                UUID.fromString(row.getString("request_id")),
                UUID.fromString(row.getString("user_message_id")),
                row.getLong("user_sequence"),
                readId(row, "page_journey_id"),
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
