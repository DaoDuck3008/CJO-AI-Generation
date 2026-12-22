package com.example.cjoagent.layer.infrastructure.adapter.outbound.mysql;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.example.cjoagent.layer.application.port.outbound.AgentProposalRepositoryPort;
import com.example.cjoagent.layer.domain.model.AgentProposal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

@Repository
@DependsOnDatabaseInitialization
@RequiredArgsConstructor
public class MySqlAgentProposalRepository implements AgentProposalRepositoryPort {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final Clock clock;

    /** Đọc thông tin hiển thị của đề xuất trong hội thoại. */
    @Override
    public List<AgentProposal.Summary> listByConversation(
            UUID conversationId, int offset, int limit) {
        return jdbc.query(
                """
                SELECT p.id, COALESCE(j.name, JSON_UNQUOTE(JSON_EXTRACT(p.proposal_payload, '$.name'))) AS name,
                    c.name AS campaign_name, p.kind, p.status, p.created_at,
                    COALESCE(JSON_LENGTH(p.proposal_payload, '$.issues'), 0) AS warning_count
                FROM agent_proposals p JOIN campaigns c ON c.id=p.campaign_id
                LEFT JOIN journeys j ON j.id=COALESCE(p.journey_id, p.applied_journey_id)
                WHERE p.conversation_id=?
                ORDER BY p.created_at DESC, p.id DESC LIMIT ? OFFSET ?
                """,
                (row, index) ->
                        new AgentProposal.Summary(
                                readId(row, "id"),
                                row.getString("name"),
                                row.getString("campaign_name"),
                                AgentProposal.Kind.valueOf(row.getString("kind")),
                                AgentProposal.Status.valueOf(row.getString("status")),
                                row.getInt("warning_count"),
                                row.getTimestamp("created_at").toInstant()),
                conversationId.toString(),
                limit,
                offset);
    }

    @Override
    public Optional<AgentProposal> findByOrigin(
            UUID conversationId, UUID requestId, String toolCallId) {
        return jdbc
                .query(
                        """
                        SELECT * FROM agent_proposals
                        WHERE conversation_id = ? AND origin_request_id = ? AND origin_tool_call_id = ?
                        """,
                        this::readProposal,
                        conversationId.toString(),
                        requestId.toString(),
                        toolCallId)
                .stream()
                .findFirst();
    }

    /** Lưu đề xuất đang chờ cùng toàn bộ graph trong payload. */
    @Override
    @Transactional
    public AgentProposal createProposal(
            AgentProposal.Draft draft, UUID requestId, String toolCallId) {
        UUID id = UUID.randomUUID();
        jdbc.update(
                """
                INSERT INTO agent_proposals
                    (id, conversation_id, journey_id, campaign_id, base_revision, kind, proposal_payload, origin_request_id, origin_tool_call_id, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                id.toString(),
                idText(draft.conversationId()),
                idText(draft.journeyId()),
                draft.campaignId().toString(),
                draft.baseRevision(),
                draft.kind().name(),
                encode(draft.payload()),
                requestId.toString(),
                toolCallId,
                Timestamp.from(clock.instant()));
        return findProposal(id).orElseThrow();
    }

    @Override
    public Optional<AgentProposal> findProposal(UUID id) {
        return jdbc
                .query(
                        "SELECT * FROM agent_proposals WHERE id = ?",
                        this::readProposal,
                        id.toString())
                .stream()
                .findFirst();
    }

    /** Giữ khóa đến khi giao dịch áp dụng Journey kết thúc. */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<AgentProposal> lockProposal(UUID id) {
        return jdbc
                .query(
                        "SELECT * FROM agent_proposals WHERE id = ? FOR UPDATE",
                        this::readProposal,
                        id.toString())
                .stream()
                .findFirst();
    }

    /** Ghi kết quả áp dụng trong cùng giao dịch ghi graph, chỉ chuyển từ PENDING. */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean markProposalApplied(UUID id, UUID journeyId, long revision) {
        return jdbc.update(
                        """
                        UPDATE agent_proposals
                        SET status = 'APPLIED', applied_at = ?, applied_journey_id = ?, applied_revision = ?
                        WHERE id = ? AND status = 'PENDING'
                        """,
                        Timestamp.from(clock.instant()),
                        journeyId.toString(),
                        revision,
                        id.toString())
                == 1;
    }

    private AgentProposal readProposal(ResultSet row, int index) throws SQLException {
        var applied = row.getTimestamp("applied_at");
        return new AgentProposal(
                readId(row, "id"),
                readId(row, "conversation_id"),
                readId(row, "journey_id"),
                readId(row, "campaign_id"),
                row.getObject("base_revision", Long.class),
                AgentProposal.Kind.valueOf(row.getString("kind")),
                decode(row.getString("proposal_payload")),
                AgentProposal.Status.valueOf(row.getString("status")),
                row.getTimestamp("created_at").toInstant(),
                applied == null ? null : applied.toInstant(),
                readId(row, "applied_journey_id"),
                row.getObject("applied_revision", Long.class));
    }

    private UUID readId(ResultSet row, String column) throws SQLException {
        String value = row.getString(column);
        return value == null ? null : UUID.fromString(value);
    }

    private String idText(UUID id) {
        return id == null ? null : id.toString();
    }

    private String encode(JsonNode value) {
        return value == null ? null : value.toString();
    }

    private JsonNode decode(String value) throws SQLException {
        try {
            return value == null ? null : json.readTree(value);
        } catch (JsonProcessingException ex) {
            throw new SQLException("Không đọc được JSON của trợ lý.", ex);
        }
    }
}
