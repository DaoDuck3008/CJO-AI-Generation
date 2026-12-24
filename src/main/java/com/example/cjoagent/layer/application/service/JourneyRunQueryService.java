package com.example.cjoagent.layer.application.service;

import java.sql.Timestamp;
import java.time.*;
import java.util.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.example.cjoagent.layer.application.exception.JourneyRequestException;
import com.example.cjoagent.layer.application.port.outbound.JourneyRuntimeRepositoryPort;
import com.example.cjoagent.layer.application.port.outbound.ProfileIndexPort;
import com.example.cjoagent.layer.domain.model.JourneyGraph;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class JourneyRunQueryService {
    private static final String LATEST =
            """
            NOT EXISTS (SELECT 1 FROM journey_node_profile_status x
                WHERE x.enrollment_id=p.enrollment_id AND x.step_no>p.step_no)
            """;
    private static final String PERSON_STATE =
            """
            CASE p.status WHEN 'NOT_SENT' THEN 'ACTIVE' WHEN 'FAILED' THEN 'FAILED'
                WHEN 'CANCELLED' THEN 'STOPPED' ELSE IF(p.next_node_id IS NULL,'COMPLETED','ACTIVE') END
            """;
    private static final String PEOPLE =
            """
            SELECT p.enrollment_id AS id,p.profile_id AS profileId,
            """
                    + PERSON_STATE
                    + """
                     AS state,p.node_id AS nodeId,p.id AS taskId,p.due_at AS dueAt,
                     p.node_type AS nodeType,p.status AS taskState,p.reason_code AS reason,p.reason_detail AS reasonDetail
                     FROM journey_node_profile_status p WHERE p.journey_run_id=? AND
                    """
                    + LATEST;
    private static final String RUNS =
            """
            SELECT r.id,r.publication_id AS publicationId,r.scheduled_at AS scheduledAt,r.state,
                   r.closed_reason AS reason,r.started_at AS startedAt,r.finalized_at AS finalizedAt,r.matched_count AS matched,
                   r.skipped_count AS skipped,r.matched_count-r.skipped_count AS enrolled,
                   (SELECT COUNT(*) FROM journey_node_profile_status p WHERE p.journey_run_id=r.id AND
            """
                    + LATEST
                    + """
                           AND (p.status='NOT_SENT' OR (p.status='SENT' AND p.next_node_id IS NOT NULL))) AS active,
                           (SELECT COUNT(*) FROM journey_node_profile_status p WHERE p.journey_run_id=r.id AND p.status='FAILED') AS failed,
                           (SELECT COUNT(*) FROM journey_node_profile_status p WHERE p.journey_run_id=r.id AND p.status='SENT' AND p.next_node_id IS NULL) AS completed,
                           (SELECT COUNT(*) FROM journey_node_profile_status p WHERE p.journey_run_id=r.id AND p.status='CANCELLED') AS stopped
                    FROM journey_runs r
                    """;
    private final JdbcTemplate jdbc;
    private final JourneyRuntimeRepositoryPort runtime;
    private final ProfileService profiles;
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

    public Page runs(UUID journey, String state, Instant from, Instant to, int offset, int limit) {
        if (from != null && to != null && from.isAfter(to)) {
            throw JourneyRequestException.invalid("from", "Khoảng ngày không hợp lệ.");
        }
        var query = new StringBuilder(RUNS).append(" WHERE r.journey_id=?");
        List<Object> args = new ArrayList<>(List.of(journey.toString()));
        append(query, args, " AND r.state=?", state);
        append(query, args, " AND r.scheduled_at>=?", from == null ? null : Timestamp.from(from));
        append(query, args, " AND r.scheduled_at<=?", to == null ? null : Timestamp.from(to));
        return page(query, args, " ORDER BY r.scheduled_at DESC,r.id DESC", offset, limit);
    }

    /** Các lượt của một hồ sơ, mỗi lượt lấy trạng thái ở bước mới nhất. */
    public List<Map<String, Object>> history(String profileId) {
        return jdbc.queryForList(
                """
                SELECT p.enrollment_id AS enrollmentId,j.id AS journeyId,j.name AS journeyName,
                       r.id AS runId,r.scheduled_at AS scheduledAt,p.reason_code AS reason,
                """
                        + PERSON_STATE
                        + """
                         AS state FROM journey_node_profile_status p
                         JOIN journey_runs r ON r.id=p.journey_run_id
                         JOIN journeys j ON j.id=r.journey_id WHERE p.profile_id=? AND
                        """
                        + LATEST
                        + " ORDER BY r.scheduled_at DESC,p.enrollment_id LIMIT 50",
                profileId);
    }

    public Detail detail(UUID journey, UUID run) {
        var row = findRun(journey, run);
        var nodes =
                jdbc.queryForList(
                        """
                        SELECT node_id AS nodeId,SUM(status='NOT_SENT') AS active,SUM(status='SENT') AS completed,
                               SUM(status='FAILED') AS failed
                        FROM journey_node_profile_status WHERE journey_run_id=? GROUP BY node_id
                        """,
                        run.toString());
        var now = Timestamp.from(clock.instant());
        var queue =
                jdbc.queryForMap(
                        """
                        SELECT COUNT(CASE WHEN p.status='NOT_SENT' THEN 1 END) AS pending,
                            COUNT(CASE WHEN p.status='NOT_SENT' AND p.due_at<? AND j.status='ACTIVE' THEN 1 END) AS overdue,
                            COUNT(CASE WHEN p.status='NOT_SENT' AND p.lease_until<? THEN 1 END) AS expiredLeases,
                            COUNT(CASE WHEN o.state='UNKNOWN' THEN 1 END) AS unknownSends
                        FROM journey_node_profile_status p JOIN journey_runs r ON r.id=p.journey_run_id
                        JOIN journeys j ON j.id=r.journey_id LEFT JOIN send_operations o ON o.task_id=p.id
                        WHERE r.id=?
                        """,
                        now,
                        now,
                        run.toString());
        return new Detail(row, nodes, queue);
    }

    public JourneyGraph graph(UUID journey, UUID run) {
        findRun(journey, run);
        return runtime.graph(run);
    }

    public Page enrollments(
            UUID journey, UUID run, String state, UUID node, String search, int offset, int limit) {
        findRun(journey, run);
        var query = new StringBuilder(PEOPLE);
        List<Object> args = new ArrayList<>(List.of(run.toString()));
        append(query, args, " AND (" + PERSON_STATE + ")=?", state);
        append(query, args, " AND p.node_id=?", node == null ? null : node.toString());
        append(query, args, " AND LOCATE(?,p.profile_id)>0", search);
        var page = page(query, args, " ORDER BY p.profile_id,p.enrollment_id", offset, limit);
        addContacts(page.items());
        return page;
    }

    /** Đọc các bước của khách và các lần gửi ghi trong JSON của từng operation. */
    public Timeline timeline(UUID journey, UUID run, UUID enrollment) {
        findRun(journey, run);
        var id = enrollment.toString();
        var person =
                jdbc.queryForList(PEOPLE + " AND p.enrollment_id=?", run.toString(), id).stream()
                        .findFirst()
                        .orElseThrow(
                                () ->
                                        JourneyRequestException.missing(
                                                "ENROLLMENT_NOT_FOUND",
                                                "Không tìm thấy lượt khách."));
        addContacts(List.of(person));
        var tasks =
                jdbc.queryForList(
                        """
                        SELECT id,step_no AS stepNo,node_id AS nodeId,node_type AS nodeType,status AS state,
                        due_at AS dueAt,wait_started_at AS waitStartedAt,failure_count AS readRetries,
                        branch_key AS branchKey,next_node_id AS toNodeId,reason_code AS reason,reason_detail AS reasonDetail,processed_at AS decidedAt,event_id AS eventId
                        FROM journey_node_profile_status WHERE enrollment_id=? ORDER BY step_no
                        """,
                        id);
        var sends =
                jdbc.queryForList(
                        """
                                SELECT o.id,o.task_id AS taskId,o.state,o.connector_id AS connectorId,
                                o.template_id AS templateId,o.template_version AS templateVersion,o.recipient,o.prepared_at AS preparedAt,
                        COALESCE(JSON_UNQUOTE(JSON_EXTRACT(o.prepared_payload,'$.route.mode')),'SIMULATED') AS sendMode
                                FROM send_operations o JOIN journey_node_profile_status p ON p.id=o.task_id
                                WHERE p.enrollment_id=? ORDER BY p.step_no
                        """,
                        id);
        var attempts =
                jdbc.queryForList(
                        """
                        SELECT a.id,o.id AS operationId,a.attemptNo,a.state,a.startedAt,a.finishedAt,a.resultCode,a.providerRequestId
                        FROM send_operations o JOIN journey_node_profile_status p ON p.id=o.task_id
                        JOIN JSON_TABLE(o.attempts,'$[*]' COLUMNS(
                            id CHAR(36) PATH '$.id', attemptNo INT PATH '$.attemptNo', state VARCHAR(24) PATH '$.state',
                            startedAt VARCHAR(40) PATH '$.startedAt', finishedAt VARCHAR(40) PATH '$.finishedAt',
                            resultCode VARCHAR(80) PATH '$.resultCode',
                            providerRequestId VARCHAR(128) PATH '$.providerRequestId')) a
                        WHERE p.enrollment_id=? ORDER BY p.step_no,a.attemptNo
                        """,
                        id);
        var events =
                jdbc.queryForList(
                        """
                        SELECT id,operation_id AS operationId,event_type AS eventType,source,occurred_at AS occurredAt,received_at AS receivedAt
                        FROM journey_events WHERE enrollment_id=? ORDER BY received_at,id
                        """,
                        id);
        return new Timeline(person, tasks, sends, attempts, events);
    }

    /** Tên và email đọc từ hồ sơ hiện tại. Khi ES lỗi, tiến độ vẫn xem được và chỉ thiếu hai trường này. */
    private void addContacts(List<Map<String, Object>> people) {
        try {
            var found =
                    profiles.getAll(
                            people.stream().map(row -> (String) row.get("profileId")).toList());
            for (var person : people) {
                var profile = found.get((String) person.get("profileId"));
                if (profile != null) {
                    person.put("fullName", profile.attributes().get("full_name"));
                    person.put("email", profile.attributes().get("email"));
                }
            }
        } catch (ProfileIndexPort.Unavailable ex) {
            // Màn này tự tải lại vài giây một lần nên không ghi kèm stack trace.
            log.warn("Customer contacts unavailable, showing progress without them.");
        }
    }

    private Map<String, Object> findRun(UUID journey, UUID run) {
        return jdbc
                .queryForList(
                        RUNS + " WHERE r.journey_id=? AND r.id=?",
                        journey.toString(),
                        run.toString())
                .stream()
                .findFirst()
                .orElseThrow(
                        () ->
                                JourneyRequestException.missing(
                                        "RUN_NOT_FOUND", "Không tìm thấy kỳ chạy."));
    }

    private void append(StringBuilder sql, List<Object> args, String fragment, Object value) {
        if (value != null && (!(value instanceof String text) || !text.isBlank())) {
            sql.append(fragment);
            args.add(value);
        }
    }

    private Page page(StringBuilder sql, List<Object> args, String order, int offset, int limit) {
        if (offset < 0 || limit < 1 || limit > 100) {
            throw JourneyRequestException.invalid("limit", "Chọn một trang từ 1 đến 100 bản ghi.");
        }
        sql.append(order).append(" LIMIT ? OFFSET ?");
        args.add(limit + 1);
        args.add(offset);
        var rows = jdbc.queryForList(sql.toString(), args.toArray());
        return new Page(
                rows.stream().limit(limit).toList(), rows.size() > limit ? offset + limit : null);
    }
}
