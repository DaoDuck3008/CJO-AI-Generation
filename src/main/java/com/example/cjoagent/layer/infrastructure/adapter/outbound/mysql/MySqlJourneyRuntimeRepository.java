package com.example.cjoagent.layer.infrastructure.adapter.outbound.mysql;

import java.sql.*;
import java.time.Instant;
import java.util.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.example.cjoagent.layer.application.port.outbound.JourneyRuntimeRepositoryPort;
import com.example.cjoagent.layer.domain.enum_constant.ActivationNodeType;
import com.example.cjoagent.layer.domain.model.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.*;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class MySqlJourneyRuntimeRepository implements JourneyRuntimeRepositoryPort {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    private record Snapshot(
            JourneyGraph.Metadata metadata,
            List<StoredNode> nodes,
            List<JourneyGraph.Edge> edges) {}

    private record StoredNode(
            UUID id,
            ActivationNodeType type,
            String label,
            JourneyGraph.Position position,
            JsonNode configuration) {}

    @Override
    public List<UUID> activeJourneys() {
        return jdbc.query(
                "SELECT id FROM journeys WHERE status='ACTIVE' ORDER BY id",
                (r, i) -> uuid(r, "id"));
    }

    @Override
    public boolean needsEvaluation(UUID journey, UUID publication, Instant at) {
        return jdbc
                .query(
                        """
                        SELECT publication_id,state FROM journey_runs WHERE journey_id=? AND scheduled_at=?
                        """,
                        (r, i) ->
                                publication.toString().equals(r.getString(1))
                                        && "RETRY_PENDING".equals(r.getString(2)),
                        journey.toString(),
                        Timestamp.from(at))
                .stream()
                .findFirst()
                .orElse(true);
    }

    /** Khép kỳ chờ thử lại đã ra khỏi cửa sổ chạy bù. */
    @Override
    public void closeExpired(UUID journey, Instant oldest) {
        jdbc.update(
                """
                UPDATE journey_runs SET state='SKIPPED',closed_reason='OUTSIDE_CATCH_UP_WINDOW'
                WHERE journey_id=? AND state='RETRY_PENDING' AND scheduled_at<?
                """,
                journey.toString(),
                Timestamp.from(oldest));
    }

    /** Tạo lại bước kế bị thiếu từ đích đã ghi trên dòng SENT, trả số bước vừa tạo. */
    @Override
    @Transactional
    public int recoverMissingSteps(UUID journey, Instant now) {
        if (lockActive(journey).isEmpty()) {
            return 0;
        }
        return jdbc.update(
                """
                INSERT INTO journey_node_profile_status
                (id,journey_run_id,enrollment_id,profile_id,step_no,node_id,node_type,status,due_at,created_at)
                SELECT UUID(),p.journey_run_id,p.enrollment_id,p.profile_id,p.step_no+1,p.next_node_id,n.node_type,
                    'NOT_SENT',?,?
                FROM journey_node_profile_status p JOIN journey_runs r ON r.id=p.journey_run_id
                JOIN JSON_TABLE(r.graph_snapshot,'$.nodes[*]' COLUMNS(
                    node_id CHAR(36) PATH '$.id',node_type VARCHAR(32) PATH '$.type')) n
                    ON n.node_id=p.next_node_id
                LEFT JOIN journey_node_profile_status later ON later.enrollment_id=p.enrollment_id AND later.step_no>p.step_no
                WHERE r.journey_id=? AND p.status='SENT' AND p.next_node_id IS NOT NULL AND later.id IS NULL
                """,
                Timestamp.from(now),
                Timestamp.from(now),
                journey.toString());
    }

    @Override
    public JourneyGraph graph(UUID runId) {
        var source =
                jdbc.queryForObject(
                        "SELECT graph_snapshot FROM journey_runs WHERE id=?",
                        String.class,
                        runId.toString());
        try {
            var stored = json.readValue(source, Snapshot.class);
            var nodes =
                    stored.nodes().stream()
                            .map(
                                    n ->
                                            new JourneyGraph.Node(
                                                    n.id(),
                                                    n.type(),
                                                    n.label(),
                                                    n.position(),
                                                    json.convertValue(
                                                            n.configuration(),
                                                            JourneyNodeConfig.forType(n.type()))))
                            .toList();
            return new JourneyGraph(stored.metadata(), nodes, stored.edges());
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Không đọc được graph của kỳ.", ex);
        }
    }

    @Override
    public boolean hasInProgress(UUID journeyId) {
        return Boolean.TRUE.equals(
                jdbc.queryForObject(
                        """
                        SELECT EXISTS(SELECT 1 FROM journey_node_profile_status p JOIN journey_runs r ON r.id=p.journey_run_id
                            WHERE r.journey_id=? AND (p.status='NOT_SENT' OR
                            (p.status='SENT' AND p.next_node_id IS NOT NULL AND NOT EXISTS (
                              SELECT 1 FROM journey_node_profile_status x WHERE x.enrollment_id=p.enrollment_id AND x.step_no>p.step_no))))
                        """,
                        Boolean.class,
                        journeyId.toString()));
    }

    /** Chốt một kỳ, sau khi ES trả toàn bộ hồ sơ. Khóa Journey tuần tự hóa ghi danh và đổi graph. */
    @Override
    @Transactional
    public Optional<OpenedRun> recordRun(
            UUID journey,
            UUID publication,
            Instant at,
            JourneyGraph graph,
            List<String> matches,
            String reason,
            Instant now,
            UUID executionId) {
        var key = journey.toString();
        if (!lockActive(journey).contains(publication.toString())
                || !executionAllows(journey, executionId)) {
            return Optional.empty();
        }
        var existing =
                jdbc.query(
                        "SELECT id,state,publication_id FROM journey_runs WHERE journey_id=? AND"
                                + " scheduled_at=?",
                        (r, i) -> new String[] {r.getString(1), r.getString(2), r.getString(3)},
                        key,
                        Timestamp.from(at));
        if (!existing.isEmpty()
                && (!"RETRY_PENDING".equals(existing.getFirst()[1])
                        || !publication.toString().equals(existing.getFirst()[2]))) {
            return Optional.empty();
        }
        var run = existing.isEmpty() ? UUID.randomUUID().toString() : existing.getFirst()[0];
        if (existing.isEmpty()) {
            jdbc.update(
                    """
                    INSERT INTO journey_runs(id,journey_id,publication_id,scheduled_at,state,closed_reason,graph_snapshot,started_at)
                    VALUES (?,?,?,?,'RETRY_PENDING',?,?,?)
                    """,
                    run,
                    key,
                    publication.toString(),
                    Timestamp.from(at),
                    reason,
                    encode(graph),
                    Timestamp.from(now));
        }
        jdbc.update(
                """
                UPDATE journey_runs SET state='SKIPPED',closed_reason='SUPERSEDED'
                WHERE journey_id=? AND scheduled_at<? AND state='RETRY_PENDING'
                """,
                key,
                Timestamp.from(at));
        if (reason != null) {
            return Optional.empty();
        }
        var active =
                new HashSet<>(
                        jdbc.queryForList(
                                """
                                SELECT DISTINCT p.profile_id FROM journey_node_profile_status p JOIN journey_runs r ON r.id=p.journey_run_id
                                WHERE r.journey_id=? AND (p.status='NOT_SENT' OR (p.status='SENT' AND p.next_node_id IS NOT NULL
                                  AND NOT EXISTS(SELECT 1 FROM journey_node_profile_status x WHERE x.enrollment_id=p.enrollment_id AND x.step_no>p.step_no)))
                                """,
                                String.class,
                                key));
        var starter =
                graph.nodes().stream()
                        .filter(
                                n ->
                                        n.configuration() instanceof JourneyNodeConfig.Scheduled
                                                || n.configuration()
                                                        instanceof JourneyNodeConfig.Recurring)
                        .findFirst()
                        .orElseThrow();
        var eligible = matches.stream().filter(p -> !active.contains(p)).toList();
        jdbc.batchUpdate(
                """
                INSERT INTO journey_node_profile_status
                (id,journey_run_id,enrollment_id,profile_id,step_no,node_id,node_type,status,due_at,created_at)
                VALUES (UUID(),?,UUID(),?,1,?,?,'NOT_SENT',?,?)
                """,
                eligible,
                500,
                (statement, profile) -> {
                    statement.setString(1, run);
                    statement.setString(2, profile);
                    statement.setString(3, starter.id().toString());
                    statement.setString(4, starter.type().name());
                    statement.setTimestamp(5, Timestamp.from(now));
                    statement.setTimestamp(6, Timestamp.from(now));
                });
        jdbc.update(
                """
                UPDATE journey_runs SET state='FINALIZED',closed_reason=NULL,matched_count=?,skipped_count=?,finalized_at=? WHERE id=?
                """,
                matches.size(),
                matches.size() - eligible.size(),
                Timestamp.from(now),
                run);
        return Optional.of(
                new OpenedRun(
                        UUID.fromString(run), matches.size(), matches.size() - eligible.size()));
    }

    @Override
    public Optional<UUID> finalizedRun(UUID journey, UUID publication, Instant at) {
        return jdbc
                .query(
                        """
                        SELECT id FROM journey_runs WHERE journey_id=? AND publication_id=? AND scheduled_at=? AND state='FINALIZED'
                        """,
                        (r, i) -> uuid(r, "id"),
                        journey.toString(),
                        publication.toString(),
                        Timestamp.from(at))
                .stream()
                .findFirst();
    }

    /** Nhận một bước đủ điều kiện, giữ nguyên trạng thái nghiệp vụ khi cấp lease. */
    @Override
    @Transactional
    public Optional<NodeTask> claim(
            Instant dueCutoff, Instant now, Instant leaseUntil, UUID runId, UUID executionId) {
        var token = UUID.randomUUID();
        RowMapper<NodeTask> mapper =
                (r, i) ->
                        new NodeTask(
                                uuid(r, "id"),
                                uuid(r, "journey_id"),
                                uuid(r, "journey_run_id"),
                                uuid(r, "enrollment_id"),
                                r.getLong("step_no"),
                                uuid(r, "node_id"),
                                token,
                                r.getString("profile_id"),
                                instant(r, "wait_started_at"),
                                r.getInt("failure_count"),
                                executionId,
                                r.getBoolean("bypass_wait"));
        var rows =
                executionId == null
                        ? claimScheduled(mapper, dueCutoff, now)
                        : claimManual(mapper, dueCutoff, now, runId, executionId);
        rows.forEach(
                row ->
                        jdbc.update(
                                "UPDATE journey_node_profile_status SET claim_token=?,lease_until=?"
                                        + " WHERE id=?",
                                token.toString(),
                                Timestamp.from(leaseUntil),
                                row.id().toString()));
        return rows.stream().findFirst();
    }

    /**
     * Đi theo ix_status_due để chỉ đọc bước đã đến hạn, không duyệt khách còn đang chờ. Thứ tự join
     * được giữ cố định vì đi từ Journey sẽ phải đọc cả lịch sử.
     */
    private List<NodeTask> claimScheduled(
            RowMapper<NodeTask> mapper, Instant dueCutoff, Instant now) {
        return jdbc.query(
                """
                SELECT STRAIGHT_JOIN p.*,r.journey_id,FALSE AS bypass_wait
                FROM journey_node_profile_status p FORCE INDEX (ix_status_due)
                JOIN journey_runs r ON r.id=p.journey_run_id
                JOIN journeys j ON j.id=r.journey_id
                WHERE j.status='ACTIVE' AND p.status='NOT_SENT' AND p.due_at<=?
                    AND (p.due_at<=? OR p.due_at=p.created_at)
                    AND (p.lease_until IS NULL OR p.lease_until<=?)
                    AND NOT EXISTS(SELECT 1 FROM journey_manual_executions e
                        WHERE e.journey_id=j.id AND e.state IN ('QUEUED','RUNNING'))
                    AND NOT EXISTS(SELECT 1 FROM journey_node_profile_status x
                        WHERE x.enrollment_id=p.enrollment_id AND x.step_no>p.step_no)
                ORDER BY p.due_at,p.id LIMIT 1 FOR UPDATE OF p SKIP LOCKED
                """,
                mapper,
                Timestamp.from(now),
                Timestamp.from(dueCutoff),
                Timestamp.from(now));
    }

    /**
     * Chỉ nhận bước của kỳ được kích hoạt. Lần tiếp tục chỉ cho qua bước chờ có trước khi bấm, bước
     * chờ khách vừa tới vẫn tính đủ thời gian.
     */
    private List<NodeTask> claimManual(
            RowMapper<NodeTask> mapper,
            Instant dueCutoff,
            Instant now,
            UUID runId,
            UUID executionId) {
        return jdbc.query(
                """
                SELECT p.*,r.journey_id,passed.id IS NOT NULL AS bypass_wait
                FROM journey_node_profile_status p JOIN journey_runs r ON r.id=p.journey_run_id
                JOIN journeys j ON j.id=r.journey_id
                JOIN journey_manual_executions e ON e.id=? AND e.journey_run_id=p.journey_run_id
                    AND e.state='RUNNING'
                LEFT JOIN journey_manual_executions passed ON passed.id=e.id AND passed.action='CONTINUE'
                    AND p.node_type IN ('WAIT_DURATION','WAIT_UNTIL_TIME') AND p.created_at<passed.started_at
                WHERE j.status='ACTIVE' AND p.journey_run_id=? AND p.status='NOT_SENT'
                    AND (p.lease_until IS NULL OR p.lease_until<=?)
                    AND (passed.id IS NOT NULL
                      OR ((p.due_at<=? OR p.due_at=p.created_at) AND p.due_at<=?))
                    AND NOT EXISTS(SELECT 1 FROM journey_node_profile_status x
                        WHERE x.enrollment_id=p.enrollment_id AND x.step_no>p.step_no)
                ORDER BY p.due_at,p.id LIMIT 1 FOR UPDATE OF p SKIP LOCKED
                """,
                mapper,
                executionId.toString(),
                runId.toString(),
                Timestamp.from(now),
                Timestamp.from(dueCutoff),
                Timestamp.from(now));
    }

    @Override
    @Transactional
    public boolean lockClaim(NodeTask task, Instant now) {
        return !lockActive(task.journeyId()).isEmpty()
                && executionAllows(task.journeyId(), task.executionId())
                && !jdbc.query(
                                """
                                SELECT id FROM journey_node_profile_status WHERE id=? AND status='NOT_SENT'
                                AND claim_token=? AND lease_until>? FOR UPDATE
                                """,
                                (r, i) -> r.getString(1),
                                task.id().toString(),
                                task.claimToken().toString(),
                                Timestamp.from(now))
                        .isEmpty();
    }

    @Override
    @Transactional
    public boolean defer(
            NodeTask task, Instant until, Instant now, boolean waiting, boolean failedAttempt) {
        if (!lockClaim(task, now)) {
            return false;
        }
        return jdbc.update(
                        """
                        UPDATE journey_node_profile_status SET due_at=?,lease_until=NULL,claim_token=NULL,
                            wait_started_at=COALESCE(wait_started_at,?),failure_count=failure_count+? WHERE id=?
                        """,
                        Timestamp.from(until),
                        waiting ? Timestamp.from(now) : null,
                        failedAttempt ? 1 : 0,
                        task.id().toString())
                == 1;
    }

    /** Ghi nhánh đã chọn và tạo dòng bước kế trong cùng giao dịch. */
    @Override
    @Transactional
    public boolean finish(NodeTask task, NodeDecision decision, Instant now) {
        if (!lockClaim(task, now)) {
            return false;
        }
        var edge = decision.edge();
        var next = decision.next();
        jdbc.update(
                """
                UPDATE journey_node_profile_status SET status=?,processed_at=?,claim_token=NULL,lease_until=NULL,
                branch_key=?,next_node_id=?,reason_code=?,reason_detail=?,event_id=? WHERE id=?
                """,
                edge == null ? "FAILED" : "SENT",
                Timestamp.from(now),
                edge == null ? null : edge.branchKey(),
                next == null ? null : next.id().toString(),
                decision.reason(),
                decision.detail(),
                decision.eventId(),
                task.id().toString());
        if (next != null) {
            jdbc.update(
                    """
                    INSERT INTO journey_node_profile_status
                    (id,journey_run_id,enrollment_id,profile_id,step_no,node_id,node_type,status,due_at,created_at)
                    VALUES (UUID(),?,?,?,?,?,?,'NOT_SENT',?,?)
                    """,
                    task.runId().toString(),
                    task.enrollmentId().toString(),
                    task.profileId(),
                    task.stepNo() + 1,
                    next.id().toString(),
                    next.type().name(),
                    Timestamp.from(now),
                    Timestamp.from(now));
        }
        return true;
    }

    private boolean executionAllows(UUID journey, UUID execution) {
        if (execution == null) {
            return jdbc.query(
                            """
                            SELECT id FROM journey_manual_executions WHERE journey_id=? AND state IN ('QUEUED','RUNNING') FOR UPDATE
                            """,
                            (r, i) -> r.getString(1),
                            journey.toString())
                    .isEmpty();
        }
        return !jdbc.query(
                        """
                        SELECT id FROM journey_manual_executions WHERE journey_id=? AND id=? AND state='RUNNING' FOR UPDATE
                        """,
                        (r, i) -> r.getString(1),
                        journey.toString(),
                        execution.toString())
                .isEmpty();
    }

    private List<String> lockActive(UUID id) {
        return jdbc.query(
                "SELECT publication_id FROM journeys WHERE id=? AND status='ACTIVE' FOR UPDATE",
                (r, i) -> r.getString(1),
                id.toString());
    }

    private String encode(JourneyGraph graph) {
        try {
            return json.writeValueAsString(graph);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Không lưu được graph của kỳ.", ex);
        }
    }

    private static UUID uuid(ResultSet row, String column) throws SQLException {
        return UUID.fromString(row.getString(column));
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        var value = row.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
