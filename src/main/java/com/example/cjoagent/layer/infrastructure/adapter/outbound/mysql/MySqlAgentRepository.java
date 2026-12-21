package com.example.cjoagent.layer.infrastructure.adapter.outbound.mysql;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.example.cjoagent.layer.application.port.outbound.AgentRepositoryPort;
import com.example.cjoagent.layer.domain.model.AgentConversation;
import com.example.cjoagent.layer.domain.model.AgentMessage;
import com.example.cjoagent.layer.domain.model.AgentProposal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

@Repository
@DependsOnDatabaseInitialization
@RequiredArgsConstructor
public class MySqlAgentRepository implements AgentRepositoryPort {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    /** Tạo hộp thoại chung và đọc thời điểm do MySQL cấp. */
    @Override
    @Transactional
    public AgentConversation createConversation(String title) {
        UUID id = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO agent_conversations (id, title) VALUES (?, ?)", id.toString(), title);
        return findConversation(id).orElseThrow();
    }

    @Override
    public Optional<AgentConversation> findConversation(UUID id) {
        return jdbc
                .query(
                        "SELECT * FROM agent_conversations WHERE id = ?",
                        this::readConversation,
                        id.toString())
                .stream()
                .findFirst();
    }

    /** Tuần tự hóa bắt đầu lượt và ghi tin nhắn của một hội thoại. */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean lockConversation(UUID id) {
        return !jdbc.queryForList(
                        "SELECT id FROM agent_conversations WHERE id = ? FOR UPDATE",
                        String.class,
                        id.toString())
                .isEmpty();
    }

    @Override
    public Optional<AgentMessage> findMessage(UUID id) {
        return jdbc
                .query(
                        "SELECT * FROM agent_messages WHERE id = ?",
                        this::readMessage,
                        id.toString())
                .stream()
                .findFirst();
    }

    @Override
    public List<AgentMessage> listVisibleMessages(
            UUID conversationId, long afterSequence, int limit) {
        return jdbc.query(
                """
                SELECT * FROM agent_messages WHERE conversation_id = ? AND sequence_no > ?
                    AND (role = 'USER' OR (role = 'ASSISTANT' AND tool_calls IS NULL))
                ORDER BY sequence_no LIMIT ?
                """,
                this::readMessage,
                conversationId.toString(),
                afterSequence,
                limit);
    }

    @Override
    public List<AgentMessage> recentMessages(UUID conversationId, int limit) {
        return jdbc.query(
                        """
                        SELECT * FROM agent_messages WHERE conversation_id = ?
                        ORDER BY sequence_no DESC LIMIT ?
                        """,
                        this::readMessage,
                        conversationId.toString(),
                        limit)
                .reversed();
    }

    @Override
    public List<AgentConversation> listConversations(int offset, int limit) {
        return jdbc.query(
                "SELECT * FROM agent_conversations ORDER BY updated_at DESC, id DESC LIMIT ? OFFSET"
                        + " ?",
                this::readConversation,
                limit,
                offset);
    }

    @Override
    public List<AgentMessage> listMessages(UUID conversationId, long afterSequence, int limit) {
        return jdbc.query(
                """
                SELECT * FROM agent_messages WHERE conversation_id = ? AND sequence_no > ?
                ORDER BY sequence_no LIMIT ?
                """,
                this::readMessage,
                conversationId.toString(),
                afterSequence,
                limit);
    }

    /** Khóa hội thoại trước khi cấp số thứ tự và cập nhật thời điểm hoạt động. */
    @Override
    @Transactional
    public AgentMessage appendMessage(UUID conversationId, AgentMessage.Entry entry) {
        String key = conversationId.toString();
        if (!lockConversation(conversationId)) {
            throw new IllegalArgumentException("Không tìm thấy hội thoại để thêm tin nhắn.");
        }
        // Khóa đọc lấy số mới nhất kể cả khi transaction đã mở snapshot trước đó.
        long sequence =
                jdbc
                                .queryForList(
                                        """
                                        SELECT sequence_no FROM agent_messages WHERE conversation_id = ?
                                        ORDER BY sequence_no DESC LIMIT 1 FOR UPDATE
                                        """,
                                        Long.class,
                                        key)
                                .stream()
                                .findFirst()
                                .orElse(0L)
                        + 1;
        String id = UUID.randomUUID().toString();
        jdbc.update(
                """
                INSERT INTO agent_messages
                    (id, conversation_id, sequence_no, role, content, tool_calls, tool_call_id)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                id,
                key,
                sequence,
                entry.role().name(),
                entry.content(),
                encode(entry.toolCalls()),
                entry.toolCallId());
        jdbc.update(
                "UPDATE agent_conversations SET updated_at = CURRENT_TIMESTAMP(6) WHERE id = ?",
                key);
        return jdbc.queryForObject(
                "SELECT * FROM agent_messages WHERE id = ?", this::readMessage, id);
    }

    /** Lưu đề xuất đang chờ cùng toàn bộ graph trong payload. */
    @Override
    @Transactional
    public AgentProposal createProposal(AgentProposal.Draft draft) {
        UUID id = UUID.randomUUID();
        jdbc.update(
                """
                INSERT INTO agent_proposals
                    (id, conversation_id, journey_id, campaign_id, base_revision, kind, proposal_payload)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                id.toString(),
                idText(draft.conversationId()),
                idText(draft.journeyId()),
                draft.campaignId().toString(),
                draft.baseRevision(),
                draft.kind().name(),
                encode(draft.payload()));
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
    public boolean markProposalApplied(UUID id, UUID journeyId) {
        return jdbc.update(
                        """
                        UPDATE agent_proposals
                        SET status = 'APPLIED', applied_at = CURRENT_TIMESTAMP(6), applied_journey_id = ?
                        WHERE id = ? AND status = 'PENDING'
                        """,
                        journeyId.toString(),
                        id.toString())
                == 1;
    }

    private AgentConversation readConversation(ResultSet row, int index) throws SQLException {
        return new AgentConversation(
                readId(row, "id"),
                row.getString("title"),
                row.getTimestamp("created_at").toInstant(),
                row.getTimestamp("updated_at").toInstant());
    }

    private AgentMessage readMessage(ResultSet row, int index) throws SQLException {
        return new AgentMessage(
                readId(row, "id"),
                readId(row, "conversation_id"),
                row.getLong("sequence_no"),
                AgentMessage.Role.valueOf(row.getString("role")),
                row.getString("content"),
                decode(row.getString("tool_calls")),
                row.getString("tool_call_id"),
                row.getTimestamp("created_at").toInstant());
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
                readId(row, "applied_journey_id"));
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
