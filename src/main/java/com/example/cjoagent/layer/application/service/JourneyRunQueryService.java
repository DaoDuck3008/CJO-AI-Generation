package com.example.cjoagent.layer.application.service;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.example.cjoagent.layer.application.port.outbound.JourneyRuntimeRepositoryPort;
import com.example.cjoagent.layer.domain.model.JourneyGraph;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class JourneyRunQueryService {
    private final JdbcTemplate jdbc;
    private final JourneyRuntimeRepositoryPort runtime;
    private final Clock clock;

    public record Page(List<Map<String, Object>> items, Integer nextOffset) {}

    public record Detail(
            Map<String, Object> run, List<Map<String, Object>> nodes, Map<String, Object> queue) {}

    public record Timeline(
            Map<String, Object> enrollment,
            List<Map<String, Object>> tasks,
            List<Map<String, Object>> sends,
            List<Map<String, Object>> attempts,
            List<Map<String, Object>> events) {}

    private static final String RUN_FIELDS =
            """
            SELECT r.id,r.publication_id AS publicationId,r.scheduled_at AS scheduledAt,r.state,
                r.closed_reason AS reason,r.finalized_at AS finalizedAt,
                (SELECT COUNT(*) FROM run_segment_matches m WHERE m.run_id=r.id AND m.evaluation_no=r.evaluation_no
                    AND m.outcome IN ('ENROLLED','ALREADY_ACTIVE')) AS matched,
                (SELECT COUNT(*) FROM enrollments e WHERE e.run_id=r.id) AS enrolled,
                (SELECT COUNT(*) FROM run_segment_matches m WHERE m.run_id=r.id AND m.evaluation_no=r.evaluation_no
                    AND m.outcome='ALREADY_ACTIVE') AS skipped,
                (SELECT COUNT(*) FROM enrollments e WHERE e.run_id=r.id AND e.state='ACTIVE') AS active,
                (SELECT COUNT(*) FROM enrollments e WHERE e.run_id=r.id AND e.state='FAILED') AS failed,
                (SELECT COUNT(*) FROM enrollments e WHERE e.run_id=r.id AND e.state='COMPLETED') AS completed,
                (SELECT COUNT(*) FROM enrollments e WHERE e.run_id=r.id AND e.state='STOPPED') AS stopped
            FROM journey_runs r
            """;
    private static final String ENROLLMENT_FIELDS =
            """
            SELECT e.id,e.profile_id AS profileId,e.state,e.started_at AS startedAt,e.ended_at AS endedAt,
                   e.end_reason AS reason,t.node_id AS nodeId,t.id AS taskId,t.due_at AS dueAt,
                   t.node_type AS nodeType,t.state AS taskState,t.wait_started_at AS waitStartedAt
            FROM enrollments e
            LEFT JOIN node_tasks t ON t.enrollment_id=e.id AND t.step_no=e.current_step_no
            """;

    /** Danh sách kỳ lọc trước phân trang, thứ tự ổn định theo lịch và ID. */
    public Page runs(UUID journey, String state, Instant from, Instant to, int offset, int limit) {
        validatePage(offset, limit);
        if (from != null && to != null && from.isAfter(to)) {
            throw JourneyRequestException.invalid(
                    "from", "Thời gian bắt đầu phải trước thời gian kết thúc.");
        }
        var sql = new StringBuilder(RUN_FIELDS).append(" WHERE r.journey_id=?");
        List<Object> parameters = new ArrayList<>(List.of(journey.toString()));
        append(sql, parameters, " AND r.state=?", state);
        append(
                sql,
                parameters,
                " AND r.scheduled_at>=?",
                from == null ? null : Timestamp.from(from));
        append(sql, parameters, " AND r.scheduled_at<=?", to == null ? null : Timestamp.from(to));
        return page(sql, parameters, " ORDER BY r.scheduled_at DESC,r.id DESC", offset, limit);
    }

    public Detail detail(UUID journey, UUID run) {
        var record = findRun(journey, run);
        var nodes =
                jdbc.queryForList(
                        """
                        SELECT t.node_id AS nodeId,
                            SUM(t.state IN ('PENDING','CLAIMED')) AS active,
                            SUM(t.state='DONE' AND n.outcome='COMPLETED') AS completed,
                            SUM(t.state='DONE' AND n.outcome='FAILED') AS failed
                        FROM node_tasks t JOIN enrollments e ON e.id=t.enrollment_id
                        LEFT JOIN node_transitions n ON n.task_id=t.id
                        WHERE e.run_id=? GROUP BY t.node_id
                        """,
                        run.toString());
        var now = Timestamp.from(clock.instant());
        var queue =
                jdbc.queryForMap(
                        """
                        SELECT COUNT(CASE WHEN t.state='PENDING' THEN 1 END) AS pending,
                            COUNT(CASE WHEN t.state='PENDING' AND t.due_at<? AND j.execution_state='RUNNING' THEN 1 END) AS overdue,
                            COUNT(CASE WHEN t.state='CLAIMED' AND t.lease_until<? THEN 1 END) AS expiredLeases,
                            MIN(CASE WHEN t.state='PENDING' AND t.due_at<? AND j.execution_state='RUNNING' THEN t.due_at END) AS oldestDueAt,
                            COUNT(CASE WHEN o.state='UNKNOWN' THEN 1 END) AS unknownSends
                        FROM node_tasks t JOIN enrollments e ON e.id=t.enrollment_id
                        JOIN journey_runs r ON r.id=e.run_id JOIN journeys j ON j.id=r.journey_id
                        LEFT JOIN send_operations o ON o.task_id=t.id
                        WHERE e.run_id=?
                        """,
                        now,
                        now,
                        now,
                        run.toString());
        return new Detail(record, nodes, queue);
    }

    public JourneyGraph graph(UUID journey, UUID run) {
        return runtime.publication(
                        UUID.fromString(findRun(journey, run).get("publicationId").toString()))
                .graph();
    }

    public Page enrollments(
            UUID journey, UUID run, String state, UUID node, String search, int offset, int limit) {
        validatePage(offset, limit);
        findRun(journey, run);
        var sql = new StringBuilder(ENROLLMENT_FIELDS).append(" WHERE e.run_id=?");
        List<Object> parameters = new ArrayList<>(List.of(run.toString()));
        append(sql, parameters, " AND e.state=?", state);
        append(sql, parameters, " AND t.node_id=?", node == null ? null : node.toString());
        append(sql, parameters, " AND LOCATE(?,e.profile_id)>0", search);
        return page(sql, parameters, " ORDER BY e.started_at,e.id", offset, limit);
    }

    /** Timeline trả mã, trạng thái và mốc thời gian, giữ payload và người nhận trong kho gửi. */
    public Timeline timeline(UUID journey, UUID run, UUID enrollment) {
        findRun(journey, run);
        var id = enrollment.toString();
        var person =
                jdbc
                        .queryForList(
                                ENROLLMENT_FIELDS + " WHERE e.id=? AND e.run_id=?",
                                id,
                                run.toString())
                        .stream()
                        .findFirst()
                        .orElseThrow(
                                () ->
                                        JourneyRequestException.missing(
                                                "ENROLLMENT_NOT_FOUND",
                                                "Không tìm thấy lượt khách."));
        var tasks =
                jdbc.queryForList(
                        """
                        SELECT t.id,t.step_no AS stepNo,t.node_id AS nodeId,t.node_type AS nodeType,t.state,
                            t.due_at AS dueAt,t.wait_started_at AS waitStartedAt,t.failure_count AS readRetries,
                            n.branch_key AS branchKey,n.to_node_id AS toNodeId,n.outcome,n.reason_code AS reason,
                            n.decided_at AS decidedAt,JSON_UNQUOTE(JSON_EXTRACT(n.evidence,'$.eventId')) AS eventId
                        FROM node_tasks t LEFT JOIN node_transitions n ON n.task_id=t.id
                        WHERE t.enrollment_id=? ORDER BY t.step_no
                        """,
                        id);
        var sends =
                jdbc.queryForList(
                        """
                        SELECT o.id,o.task_id AS taskId,o.state,o.connector_id AS connectorId,
                            o.template_id AS templateId,o.template_version AS templateVersion,o.prepared_at AS preparedAt
                        FROM send_operations o JOIN node_tasks t ON t.id=o.task_id
                        WHERE t.enrollment_id=? ORDER BY t.step_no
                        """,
                        id);
        var attempts =
                jdbc.queryForList(
                        """
                        SELECT a.id,a.operation_id AS operationId,a.attempt_no AS attemptNo,a.state,
                            a.started_at AS startedAt,a.finished_at AS finishedAt,a.result_code AS resultCode
                        FROM send_attempts a JOIN send_operations o ON o.id=a.operation_id JOIN node_tasks t ON t.id=o.task_id
                        WHERE t.enrollment_id=? ORDER BY t.step_no,a.attempt_no
                        """,
                        id);
        var events =
                jdbc.queryForList(
                        """
                        SELECT id,operation_id AS operationId,event_type AS eventType,
                            occurred_at AS occurredAt,received_at AS receivedAt
                        FROM journey_events WHERE enrollment_id=? ORDER BY received_at,id
                        """,
                        id);
        return new Timeline(person, tasks, sends, attempts, events);
    }

    private Map<String, Object> findRun(UUID journey, UUID run) {
        return jdbc
                .queryForList(
                        RUN_FIELDS + " WHERE r.journey_id=? AND r.id=?",
                        journey.toString(),
                        run.toString())
                .stream()
                .findFirst()
                .orElseThrow(
                        () ->
                                JourneyRequestException.missing(
                                        "RUN_NOT_FOUND", "Không tìm thấy kỳ chạy."));
    }

    private static void append(
            StringBuilder sql, List<Object> parameters, String fragment, Object value) {
        if (value != null && (!(value instanceof String text) || !text.isBlank())) {
            sql.append(fragment);
            parameters.add(value);
        }
    }

    private void validatePage(int offset, int limit) {
        if (offset < 0 || limit < 1 || limit > 100) {
            throw JourneyRequestException.invalid("limit", "Chọn một trang từ 1 đến 100 bản ghi.");
        }
    }

    private Page page(
            StringBuilder sql, List<Object> parameters, String order, int offset, int limit) {
        sql.append(order).append(" LIMIT ? OFFSET ?");
        parameters.add(limit + 1);
        parameters.add(offset);
        var rows = jdbc.queryForList(sql.toString(), parameters.toArray());
        return new Page(
                rows.stream().limit(limit).toList(), rows.size() > limit ? offset + limit : null);
    }
}
