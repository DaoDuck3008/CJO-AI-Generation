package com.example.cjoagent.layer.application.service;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.cjoagent.layer.domain.model.JourneyRuntimeState;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class JourneyRuntimeControlService {
    public enum Action {
        CLOSE_ENROLLMENT,
        PAUSE,
        RESUME,
        STOP
    }

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public JourneyRuntimeState state(UUID journey) {
        return read(journey, false);
    }

    /** Điều khiển Journey dưới cùng khóa dòng với publish và chốt ghi danh. */
    @Transactional
    public JourneyRuntimeState apply(
            UUID journey, UUID publication, Long revision, Action action, String requestId) {
        var status = read(journey, true);
        if (action == null
                || revision == null
                || !Objects.equals(publication, status.publicationId())
                || revision != status.runtimeRevision()
                || !status.availableActions().contains(action.name())) {
            throw conflict("Trạng thái Journey đã đổi hoặc thao tác không khả dụng.");
        }
        var key = journey.toString();
        var enrollment =
                action == Action.STOP || action == Action.CLOSE_ENROLLMENT
                        ? "CLOSED"
                        : status.enrollmentState();
        var execution =
                switch (action) {
                    case STOP -> "STOPPED";
                    case PAUSE -> "PAUSED";
                    case RESUME -> "RUNNING";
                    case CLOSE_ENROLLMENT -> status.executionState();
                };
        if (action == Action.STOP || action == Action.CLOSE_ENROLLMENT) {
            jdbc.update(
                    """
                    DELETE m FROM run_segment_matches m JOIN journey_runs r ON r.id=m.run_id
                    WHERE r.journey_id=? AND r.state IN ('EVALUATING','RETRY_PENDING') AND m.outcome='STAGED'
                    """,
                    key);
            jdbc.update(
                    """
                    UPDATE journey_runs SET state='CLOSED',closed_reason=?,retry_at=NULL
                    WHERE journey_id=? AND state IN ('EVALUATING','RETRY_PENDING')
                    """,
                    action.name(),
                    key);
            jdbc.update(
                    "UPDATE journey_schedule_cursors SET next_due_at=NULL WHERE journey_id=?", key);
        }
        if (action == Action.STOP) {
            jdbc.update(
                    """
                    UPDATE node_tasks t JOIN enrollments e ON e.id=t.enrollment_id
                    JOIN journey_runs r ON r.id=e.run_id
                    SET t.state='CANCELLED', t.claim_token=NULL,t.lease_until=NULL
                    WHERE r.journey_id=? AND e.state='ACTIVE' AND t.state IN ('CLAIMED','PENDING')
                    """,
                    key);
            jdbc.update(
                    """
                    UPDATE enrollments e JOIN journey_runs r ON r.id=e.run_id
                    SET e.state='STOPPED',e.end_reason='JOURNEY_STOPPED',e.ended_at=?
                    WHERE r.journey_id=? AND e.state='ACTIVE'
                    """,
                    Timestamp.from(clock.instant()),
                    key);
            jdbc.update("DELETE FROM active_enrollments WHERE journey_id=?", key);
        }
        jdbc.update(
                """
                UPDATE journeys SET enrollment_state=?,execution_state=?,runtime_revision=runtime_revision+1 WHERE id=?
                """,
                enrollment,
                execution,
                key);
        audit(journey, publication, action.name(), requestId);
        return read(journey, false);
    }

    /** Đưa riêng tác vụ WAIT hiện hành về hạn hiện tại. */
    @Transactional
    public Map<String, Object> skipWait(
            UUID journey, UUID run, UUID enrollment, UUID task, String requestId) {
        var state = read(journey, true);
        if (task == null || !"RUNNING".equals(state.executionState())) {
            throw conflict("Journey đang không chạy.");
        }
        var now = clock.instant();
        int changed =
                jdbc.update(
                        """
                        UPDATE node_tasks t JOIN enrollments e ON e.id=t.enrollment_id
                        JOIN journey_runs r ON r.id=e.run_id
                        SET t.due_at=?
                        WHERE r.journey_id=? AND r.id=? AND r.publication_id=? AND e.id=? AND t.id=?
                            AND e.state='ACTIVE' AND e.current_step_no=t.step_no AND t.state='PENDING'
                            AND t.node_type IN ('WAIT_DURATION','WAIT_UNTIL_TIME') AND t.wait_started_at IS NOT NULL
                            AND t.due_at>?
                        """,
                        Timestamp.from(now),
                        journey.toString(),
                        run.toString(),
                        state.publicationId().toString(),
                        enrollment.toString(),
                        task.toString(),
                        Timestamp.from(now));
        if (changed != 1) {
            throw conflict("Khách không còn ở tác vụ chờ này.");
        }
        audit(journey, state.publicationId(), "SKIP_WAIT", requestId);
        return Map.of("taskId", task, "dueAt", now);
    }

    private JourneyRuntimeState read(UUID journey, boolean lock) {
        return jdbc
                .query(
                        """
                        SELECT publication_id,runtime_revision,enrollment_state,execution_state FROM journeys WHERE id=?
                        """
                                + (lock ? " FOR UPDATE" : ""),
                        (r, i) -> {
                            var published = r.getString(1);
                            var enrollment = r.getString(3);
                            var execution = r.getString(4);
                            var actions = new ArrayList<String>();
                            if (published != null && !"STOPPED".equals(execution)) {
                                if ("OPEN".equals(enrollment)) {
                                    actions.add("CLOSE_ENROLLMENT");
                                }
                                actions.add("PAUSED".equals(execution) ? "RESUME" : "PAUSE");
                                actions.add("STOP");
                            }
                            return new JourneyRuntimeState(
                                    published == null ? null : UUID.fromString(published),
                                    r.getLong(2),
                                    enrollment,
                                    execution,
                                    List.copyOf(actions));
                        },
                        journey.toString())
                .stream()
                .findFirst()
                .orElseThrow(
                        () ->
                                JourneyRequestException.missing(
                                        "JOURNEY_NOT_FOUND", "Không tìm thấy Journey."));
    }

    private void audit(UUID journey, UUID publication, String action, String requestId) {
        jdbc.update(
                "INSERT INTO audit_log (journey_id,action,publication_id,request_id) VALUES"
                        + " (?,?,?,?)",
                journey.toString(),
                action,
                publication.toString(),
                Objects.toString(requestId, "runtime"));
    }

    private JourneyRequestException conflict(String message) {
        return new JourneyRequestException(
                JourneyRequestException.Kind.CONFLICT, "RUNTIME_CONFLICT", message, Map.of());
    }
}
