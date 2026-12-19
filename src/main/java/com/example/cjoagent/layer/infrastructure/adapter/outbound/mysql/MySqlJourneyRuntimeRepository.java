package com.example.cjoagent.layer.infrastructure.adapter.outbound.mysql;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.example.cjoagent.layer.application.port.outbound.JourneyRuntimeRepositoryPort;
import com.example.cjoagent.layer.domain.enum_constant.ActivationNodeType;
import com.example.cjoagent.layer.domain.model.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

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

    /** Lấy các cấu hình Phase 04 chưa có cursor. */
    @Override
    public List<UUID> uninitialized() {
        return jdbc.query(
                """
                SELECT j.id FROM journeys j LEFT JOIN journey_schedule_cursors c ON c.journey_id=j.id
                WHERE j.status='PUBLISHED' AND (c.publication_id IS NULL OR c.publication_id<>j.publication_id)
                ORDER BY j.id LIMIT 100
                """,
                (row, i) -> uuid(row, "id"));
    }

    @Override
    public List<Cursor> due(Instant now) {
        return jdbc.query(
                """
                SELECT c.journey_id, c.publication_id, c.next_due_at FROM journey_schedule_cursors c
                JOIN journeys j ON j.id=c.journey_id AND j.publication_id=c.publication_id
                WHERE c.next_due_at<=? AND j.enrollment_state='OPEN' AND j.execution_state='RUNNING'
                ORDER BY c.next_due_at, c.journey_id LIMIT 100
                """,
                (row, i) ->
                        new Cursor(
                                uuid(row, "journey_id"),
                                uuid(row, "publication_id"),
                                row.getTimestamp("next_due_at").toInstant()),
                Timestamp.from(now));
    }

    @Override
    public Publication publication(UUID id) {
        return jdbc.queryForObject(
                "SELECT * FROM journey_publications WHERE publication_id=?",
                (row, index) ->
                        new Publication(
                                uuid(row, "journey_id"),
                                id,
                                row.getTimestamp("published_at").toInstant(),
                                decode(row.getString("graph_snapshot"))),
                id.toString());
    }

    /** Chụp graph và khởi tạo cursor dưới cùng khóa dòng Journey với publish. */
    @Override
    @Transactional
    public void initialize(Publication publication, Instant firstDue) {
        var journey = publication.journeyId();
        var stamp = publication.id();
        if (!isCurrent(journey, stamp)) {
            return;
        }
        if (Boolean.TRUE.equals(
                jdbc.queryForObject(
                        """
                        SELECT EXISTS(SELECT 1 FROM journey_schedule_cursors WHERE journey_id=? AND publication_id=?)
                        """,
                        Boolean.class,
                        journey.toString(),
                        stamp.toString()))) {
            return;
        }
        jdbc.update(
                "INSERT INTO journey_publications VALUES (?,?,?,?)",
                stamp.toString(),
                journey.toString(),
                Timestamp.from(publication.publishedAt()),
                encode(publication.graph()));
        jdbc.update(
                """
                DELETE FROM run_segment_matches WHERE outcome='STAGED' AND run_id IN (
                    SELECT id FROM journey_runs WHERE journey_id=? AND publication_id<>?)
                """,
                journey.toString(),
                stamp.toString());
        jdbc.update(
                """
                UPDATE journey_runs SET state='CLOSED', closed_reason='PUBLICATION_REPLACED', retry_at=NULL
                WHERE journey_id=? AND publication_id<>? AND state IN ('EVALUATING','RETRY_PENDING')
                """,
                journey.toString(),
                stamp.toString());
        jdbc.update("DELETE FROM journey_schedule_cursors WHERE journey_id=?", journey.toString());
        jdbc.update(
                "INSERT INTO journey_schedule_cursors VALUES (?,?,?)",
                journey.toString(),
                stamp.toString(),
                timestamp(firstDue));
    }

    /** Ghi các kỳ và dịch cursor cùng giao dịch để lịch không bị mất giữa hai thao tác. */
    @Override
    @Transactional
    public void schedule(
            Cursor cursor,
            List<Instant> expired,
            List<Instant> missed,
            Instant selected,
            Instant next) {
        var journey = cursor.journeyId().toString();
        if (!canEnroll(cursor.journeyId(), cursor.publicationId())) {
            return;
        }
        if (jdbc.update(
                        """
                        UPDATE journey_schedule_cursors SET next_due_at=?
                        WHERE journey_id=? AND publication_id=? AND next_due_at=?
                        """,
                        timestamp(next),
                        journey,
                        cursor.publicationId().toString(),
                        Timestamp.from(cursor.nextDueAt()))
                == 0) {
            return;
        }
        expired.forEach(at -> insertRun(cursor, at, "SKIPPED", "OUTSIDE_CATCH_UP_WINDOW"));
        missed.forEach(at -> insertRun(cursor, at, "SKIPPED", "SUPERSEDED"));
        if (selected != null) {
            insertRun(cursor, selected, "RETRY_PENDING", null);
            jdbc.update(
                    """
                    DELETE FROM run_segment_matches WHERE outcome='STAGED' AND run_id IN (
                        SELECT id FROM journey_runs WHERE journey_id=? AND scheduled_at<? AND state IN ('EVALUATING','RETRY_PENDING'))
                    """,
                    journey,
                    Timestamp.from(selected));
            jdbc.update(
                    """
                    UPDATE journey_runs SET state='SKIPPED', closed_reason='SUPERSEDED', retry_at=NULL
                    WHERE journey_id=? AND scheduled_at<? AND state IN ('EVALUATING','RETRY_PENDING')
                    """,
                    journey,
                    Timestamp.from(selected));
        }
    }

    private void insertRun(Cursor cursor, Instant at, String state, String reason) {
        jdbc.update(
                """
                INSERT INTO journey_runs (id, journey_id, publication_id, scheduled_at, state, closed_reason)
                VALUES (?, ?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE id=id
                """,
                UUID.randomUUID().toString(),
                cursor.journeyId().toString(),
                cursor.publicationId().toString(),
                Timestamp.from(at),
                state,
                reason);
    }

    @Override
    public List<JourneyRun> ready(Instant now) {
        return jdbc.query(
                """
                SELECT r.* FROM journey_runs r JOIN journeys j ON j.id=r.journey_id AND j.publication_id=r.publication_id
                WHERE r.state IN ('RETRY_PENDING','EVALUATING') AND (r.retry_at IS NULL OR r.retry_at<=?)
                  AND j.enrollment_state='OPEN' AND j.execution_state='RUNNING'
                ORDER BY r.scheduled_at DESC, r.id LIMIT 100
                """,
                (row, i) ->
                        new JourneyRun(
                                uuid(row, "id"),
                                uuid(row, "journey_id"),
                                uuid(row, "publication_id"),
                                row.getTimestamp("scheduled_at").toInstant(),
                                row.getLong("evaluation_no")),
                Timestamp.from(now));
    }

    @Override
    @Transactional
    public Optional<JourneyRun> begin(JourneyRun run, Instant now, Instant reclaimAt) {
        if (!canEnroll(run.journeyId(), run.publicationId())) {
            return Optional.empty();
        }
        var id = run.id().toString();
        boolean expired = reclaimAt == null;
        int changed =
                jdbc.update(
                        """
                        UPDATE journey_runs SET state=?, evaluation_no=evaluation_no+1, retry_at=?, closed_reason=?
                        WHERE id=? AND evaluation_no=? AND state IN ('RETRY_PENDING','EVALUATING')
                          AND (retry_at IS NULL OR retry_at<=?)
                        """,
                        expired ? "SKIPPED" : "EVALUATING",
                        timestamp(reclaimAt),
                        expired ? "OUTSIDE_CATCH_UP_WINDOW" : null,
                        id,
                        run.evaluationNo(),
                        Timestamp.from(now));
        if (changed == 0) {
            return Optional.empty();
        }
        jdbc.update("DELETE FROM run_segment_matches WHERE run_id=? AND outcome='STAGED'", id);
        return expired
                ? Optional.empty()
                : Optional.of(
                        new JourneyRun(
                                run.id(),
                                run.journeyId(),
                                run.publicationId(),
                                run.scheduledAt(),
                                run.evaluationNo() + 1));
    }

    /** Chỉ ghi trang nếu lần đánh giá vẫn giữ quyền trên kỳ. */
    @Override
    @Transactional
    public void stage(JourneyRun run, List<String> profiles) {
        if (!ownsEvaluation(run)) {
            return;
        }
        jdbc.batchUpdate(
                """
                INSERT INTO run_segment_matches (run_id,evaluation_no,profile_id) VALUES (?,?,?)
                ON DUPLICATE KEY UPDATE outcome=outcome
                """,
                profiles,
                500,
                (statement, profile) -> {
                    statement.setString(1, run.id().toString());
                    statement.setLong(2, run.evaluationNo());
                    statement.setString(3, profile);
                });
    }

    @Override
    @Transactional
    public void retry(JourneyRun run, Instant retryAt) {
        if (ownsEvaluation(run)) {
            jdbc.update(
                    "DELETE FROM run_segment_matches WHERE run_id=? AND evaluation_no=?",
                    run.id().toString(),
                    run.evaluationNo());
            jdbc.update(
                    "UPDATE journey_runs SET state='RETRY_PENDING',retry_at=? WHERE id=?",
                    Timestamp.from(retryAt),
                    run.id().toString());
        }
    }

    /** Công bố đủ kết quả PIT, giành quyền khách và tạo Starter trong cùng giao dịch. */
    @Override
    @Transactional
    public void finalizeEnrollment(JourneyRun run, JourneyGraph.Node starter, Instant now) {
        if (!canEnroll(run.journeyId(), run.publicationId()) || !ownsEvaluation(run)) {
            return;
        }
        var id = run.id().toString();
        var journey = run.journeyId().toString();
        jdbc.update(
                """
                UPDATE run_segment_matches m JOIN active_enrollments a
                  ON a.journey_id=? AND a.profile_id=m.profile_id
                SET m.outcome='ALREADY_ACTIVE' WHERE m.run_id=? AND m.evaluation_no=?
                """,
                journey,
                id,
                run.evaluationNo());
        jdbc.update(
                """
                INSERT INTO enrollments (id,run_id,profile_id,state,current_step_no,started_at)
                SELECT UUID(),run_id,profile_id,'ACTIVE',1,? FROM run_segment_matches
                WHERE run_id=? AND evaluation_no=? AND outcome='STAGED'
                """,
                Timestamp.from(now),
                id,
                run.evaluationNo());
        jdbc.update(
                """
                INSERT INTO active_enrollments (journey_id,profile_id,enrollment_id)
                SELECT ?,profile_id,id FROM enrollments WHERE run_id=?
                """,
                journey,
                id);
        jdbc.update(
                """
                INSERT INTO node_tasks (id,enrollment_id,step_no,node_id,node_type,state,due_at)
                SELECT UUID(),id,1,?,?,'PENDING',? FROM enrollments WHERE run_id=?
                """,
                starter.id().toString(),
                starter.type().name(),
                Timestamp.from(now),
                id);
        jdbc.update(
                "UPDATE run_segment_matches SET outcome='ENROLLED' WHERE run_id=? AND"
                        + " evaluation_no=? AND outcome='STAGED'",
                id,
                run.evaluationNo());
        jdbc.update(
                "UPDATE journey_runs SET state='FINALIZED',retry_at=NULL,finalized_at=? WHERE id=?",
                Timestamp.from(now),
                id);
    }

    /** Nhận tác vụ đến hạn hoặc hết lease. */
    @Override
    @Transactional
    public Optional<NodeTask> claim(Instant now, Instant leaseUntil) {
        var token = UUID.randomUUID();
        var tasks =
                jdbc.query(
                        """
                        SELECT t.id,t.enrollment_id,t.step_no,t.node_id,t.wait_started_at,t.failure_count,
                               e.profile_id,r.journey_id,r.publication_id
                        FROM node_tasks t
                        JOIN enrollments e ON e.id=t.enrollment_id
                        JOIN journey_runs r ON r.id=e.run_id
                        JOIN journeys j ON j.id=r.journey_id AND j.publication_id=r.publication_id
                        WHERE e.state='ACTIVE' AND e.current_step_no=t.step_no AND j.execution_state='RUNNING'
                        AND ((t.state='PENDING' AND t.due_at<=?) OR (t.state='CLAIMED' AND t.lease_until<=?))
                        ORDER BY t.due_at,t.id LIMIT 1 FOR UPDATE OF t SKIP LOCKED
                        """,
                        (row, i) ->
                                new NodeTask(
                                        uuid(row, "id"),
                                        uuid(row, "journey_id"),
                                        uuid(row, "publication_id"),
                                        uuid(row, "enrollment_id"),
                                        row.getLong("step_no"),
                                        uuid(row, "node_id"),
                                        token,
                                        row.getString("profile_id"),
                                        instant(row, "wait_started_at"),
                                        row.getInt("failure_count")),
                        Timestamp.from(now),
                        Timestamp.from(now));
        for (var task : tasks) {
            jdbc.update(
                    "UPDATE node_tasks SET state='CLAIMED',claim_token=?,lease_until=? WHERE id=?",
                    token.toString(),
                    Timestamp.from(leaseUntil),
                    task.id().toString());
        }
        return tasks.stream().findFirst();
    }

    /** Khóa theo thứ tự Journey → task để thao tác dừng có một điểm tuần tự rõ ràng. */
    @Override
    @Transactional
    public boolean lockClaim(NodeTask task, Instant now) {
        return !jdbc.query(
                                """
                                SELECT id FROM journeys WHERE id=? AND publication_id=? AND execution_state='RUNNING' FOR UPDATE
                                """,
                                (r, i) -> r.getString(1),
                                task.journeyId().toString(),
                                task.publicationId().toString())
                        .isEmpty()
                && !jdbc.query(
                                """
                                SELECT id FROM node_tasks WHERE id=? AND state='CLAIMED' AND claim_token=? AND lease_until>? FOR UPDATE
                                """,
                                (r, i) -> r.getString(1),
                                task.id().toString(),
                                task.claimToken().toString(),
                                timestamp(now))
                        .isEmpty();
    }

    /** Nhả quyền khi bước cần chờ hoặc thử lại; WAIT chỉ ghi mốc bắt đầu một lần. */
    @Override
    @Transactional
    public boolean defer(
            NodeTask task, Instant until, Instant now, boolean waiting, boolean failedAttempt) {
        if (!lockClaim(task, now)) {
            return false;
        }
        return jdbc.update(
                        """
                        UPDATE node_tasks SET state='PENDING',due_at=?,lease_until=NULL,claim_token=NULL,
                            wait_started_at=COALESCE(wait_started_at,?),failure_count=failure_count+?
                        WHERE id=?
                        """,
                        timestamp(until),
                        waiting ? timestamp(now) : null,
                        failedAttempt ? 1 : 0,
                        task.id().toString())
                == 1;
    }

    /** Ghi kết quả bước, tác vụ kế và quyền ghi danh trong cùng giao dịch. */
    @Override
    @Transactional
    public boolean finish(NodeTask task, NodeDecision decision, Instant now) {
        if (!lockClaim(task, now)) {
            return false;
        }
        var edge = decision.edge();
        var next = decision.next();
        var outcome = edge == null ? "FAILED" : "COMPLETED";
        if (jdbc.update(
                        """
                        UPDATE node_tasks SET state='DONE',claim_token=NULL,lease_until=NULL
                        WHERE id=? AND state='CLAIMED' AND claim_token=? AND lease_until>?
                        """,
                        task.id().toString(),
                        task.claimToken().toString(),
                        Timestamp.from(now))
                == 0) {
            return false;
        }
        var enrollment = task.enrollmentId().toString();
        jdbc.update(
                """
                INSERT INTO node_transitions (id,task_id,from_node_id,branch_key,to_node_id,outcome,reason_code,evidence,decided_at)
                VALUES (?,?,?,?,?,?,?,?,?)
                """,
                UUID.randomUUID().toString(),
                task.id().toString(),
                task.nodeId().toString(),
                edge == null ? null : edge.branchKey(),
                next == null ? null : next.id().toString(),
                outcome,
                decision.reason(),
                decision.eventId() == null ? null : "{\"eventId\":\"" + decision.eventId() + "\"}",
                Timestamp.from(now));
        int changed;
        if (next == null) {
            changed =
                    jdbc.update(
                            """
                            UPDATE enrollments SET state=?,ended_at=?,end_reason=?
                            WHERE id=? AND state='ACTIVE' AND current_step_no=?
                            """,
                            outcome,
                            Timestamp.from(now),
                            edge == null ? decision.reason() : "GRAPH_END",
                            enrollment,
                            task.stepNo());
            jdbc.update("DELETE FROM active_enrollments WHERE enrollment_id=?", enrollment);
        } else {
            changed =
                    jdbc.update(
                            "UPDATE enrollments SET current_step_no=? WHERE id=? AND state='ACTIVE'"
                                    + " AND current_step_no=?",
                            task.stepNo() + 1,
                            enrollment,
                            task.stepNo());
            jdbc.update(
                    """
                    INSERT INTO node_tasks (id,enrollment_id,step_no,node_id,node_type,state,due_at)
                    VALUES (?,?,?,?,?,'PENDING',?)
                    """,
                    UUID.randomUUID().toString(),
                    enrollment,
                    task.stepNo() + 1,
                    next.id().toString(),
                    next.type().name(),
                    Timestamp.from(now));
        }
        if (changed != 1) {
            throw new IllegalStateException("Tiến độ lượt khách đã thay đổi.");
        }
        return true;
    }

    private boolean canEnroll(UUID journey, UUID publication) {
        return !jdbc.query(
                        """
                        SELECT id FROM journeys WHERE id=? AND publication_id=? AND enrollment_state='OPEN'
                        AND execution_state='RUNNING' FOR UPDATE
                        """,
                        (r, i) -> r.getString(1),
                        journey.toString(),
                        publication.toString())
                .isEmpty();
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        var time = row.getTimestamp(column);
        return time == null ? null : time.toInstant();
    }

    private boolean isCurrent(UUID journey, UUID publication) {
        return jdbc.query(
                        "SELECT publication_id FROM journeys WHERE id=? AND status='PUBLISHED' FOR"
                                + " UPDATE",
                        (row, i) -> row.getString(1),
                        journey.toString())
                .contains(publication.toString());
    }

    private boolean ownsEvaluation(JourneyRun run) {
        return !jdbc.query(
                        """
                        SELECT id FROM journey_runs WHERE id=? AND state='EVALUATING' AND evaluation_no=? FOR UPDATE
                        """,
                        (row, i) -> row.getString(1),
                        run.id().toString(),
                        run.evaluationNo())
                .isEmpty();
    }

    private String encode(JourneyGraph graph) {
        try {
            return json.writeValueAsString(graph);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Không mã hóa được cấu hình phát hành.", ex);
        }
    }

    private JourneyGraph decode(String source) {
        try {
            var snapshot = json.readValue(source, Snapshot.class);
            var nodes =
                    snapshot.nodes().stream()
                            .map(
                                    node ->
                                            new JourneyGraph.Node(
                                                    node.id(),
                                                    node.type(),
                                                    node.label(),
                                                    node.position(),
                                                    json.convertValue(
                                                            node.configuration(),
                                                            JourneyNodeConfig.forType(
                                                                    node.type()))))
                            .toList();
            return new JourneyGraph(snapshot.metadata(), nodes, snapshot.edges());
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Không đọc được cấu hình phát hành.", ex);
        }
    }

    private static UUID uuid(ResultSet row, String key) throws SQLException {
        return UUID.fromString(row.getString(key));
    }

    private static Timestamp timestamp(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }
}
