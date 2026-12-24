package com.example.cjoagent.layer.application.service;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.example.cjoagent.layer.application.exception.JourneyRequestException;
import com.example.cjoagent.layer.domain.model.JourneyManualExecution;
import com.example.cjoagent.layer.domain.model.JourneyManualExecution.Action;
import com.example.cjoagent.layer.domain.model.JourneyManualExecution.State;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class JourneyManualExecutionService {
    private record Target(UUID runId, Instant scheduledAt, int waiting) {}

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final JourneySchedulerService scheduler;
    private final JourneyWorkerService worker;
    private final Clock clock;

    public record View(
            Action action,
            boolean available,
            Instant scheduledAt,
            int waiting,
            JourneyManualExecution execution) {}

    /** Cho biết hành động hợp lệ hiện tại, kể cả sau khi giao diện tải lại. */
    public View view(UUID journey) {
        var latest = latest(journey);
        if (latest != null && latest.busy()) {
            return new View(Action.CONTINUE, false, latest.scheduledAt(), 0, latest);
        }
        var publication = activePublication(journey, false);
        if (publication == null) {
            return new View(
                    latest == null ? Action.START : Action.CONTINUE, false, null, 0, latest);
        }
        var target = target(journey, publication);
        if (target != null) {
            return new View(
                    Action.CONTINUE,
                    target.waiting() > 0 && !hasClaim(journey),
                    target.scheduledAt(),
                    target.waiting(),
                    latest);
        }
        var next = scheduler.manualOccurrence(journey, publication, clock.instant());
        return new View(
                next != null || latest == null ? Action.START : Action.CONTINUE,
                next != null && !hasClaim(journey),
                next,
                0,
                latest);
    }

    /** Xếp yêu cầu bền vững. Cùng Journey chỉ có một yêu cầu đang chạy hoặc chờ. */
    public JourneyManualExecution request(
            UUID journey, Action action, Instant expectedAt, String requestId) {
        if (action == null || expectedAt == null) {
            throw JourneyRequestException.invalid(
                    "scheduledAt", "Cần hành động và mốc kỳ đang hiển thị.");
        }
        var view = view(journey);
        return transaction.execute(
                status -> {
                    var publication = activePublication(journey, true);
                    var latest = latest(journey);
                    if (latest != null && latest.busy()) {
                        return latest;
                    }
                    if (publication == null
                            || hasClaim(journey)
                            || !view.available()
                            || action != view.action()
                            || !expectedAt.equals(view.scheduledAt())) {
                        throw conflict("Kỳ hoặc trạng thái Journey đã thay đổi. Hãy tải lại.");
                    }
                    var target = target(journey, publication);
                    if ((action == Action.CONTINUE
                                    && (target == null
                                            || target.waiting() == 0
                                            || !expectedAt.equals(target.scheduledAt())))
                            || (action == Action.START
                                    && (target != null
                                            || !scheduler.canOpen(
                                                    journey, publication, expectedAt)))) {
                        throw conflict("Kỳ đã được xử lý hoặc không còn khách đang chờ.");
                    }
                    var id = UUID.randomUUID();
                    jdbc.update(
                            """
                            INSERT INTO journey_manual_executions
                            (id,journey_id,publication_id,journey_run_id,action,scheduled_at,state,requested_at,request_id)
                            VALUES (?,?,?,?,?,?,'QUEUED',?,?)
                            """,
                            id.toString(),
                            journey.toString(),
                            publication.toString(),
                            target == null ? null : target.runId().toString(),
                            action.name(),
                            Timestamp.from(expectedAt),
                            Timestamp.from(clock.instant()),
                            Objects.toString(requestId, "manual"));
                    return get(journey, id);
                });
    }

    public JourneyManualExecution get(UUID journey, UUID id) {
        return jdbc
                .query(
                        "SELECT * FROM journey_manual_executions WHERE journey_id=? AND id=?",
                        this::read,
                        journey.toString(),
                        id.toString())
                .stream()
                .findFirst()
                .orElseThrow(
                        () ->
                                JourneyRequestException.missing(
                                        "EXECUTION_NOT_FOUND", "Không tìm thấy lần kích hoạt."));
    }

    /** Một job nền lấy yêu cầu từ MySQL, bên ngoài transaction nhận việc. */
    public void processNext() {
        var now = clock.instant();
        var job =
                transaction.execute(
                        status -> {
                            jdbc.update(
                                    """
                                    UPDATE journey_manual_executions SET state='FAILED',finished_at=?,error_code='EXECUTION_INTERRUPTED'
                                    WHERE state='RUNNING' AND started_at<?
                                    """,
                                    Timestamp.from(now),
                                    Timestamp.from(now.minusSeconds(1800)));
                            var queued =
                                    jdbc
                                            .query(
                                                    """
                                                    SELECT * FROM journey_manual_executions WHERE state='QUEUED'
                                                    ORDER BY requested_at,id LIMIT 1 FOR UPDATE SKIP LOCKED
                                                    """,
                                                    this::read)
                                            .stream()
                                            .findFirst()
                                            .orElse(null);
                            if (queued != null) {
                                jdbc.update(
                                        "UPDATE journey_manual_executions SET"
                                                + " state='RUNNING',started_at=? WHERE id=?",
                                        Timestamp.from(now),
                                        queued.id().toString());
                            }
                            return queued;
                        });
        if (job == null) {
            return;
        }
        log.info(
                "Manual execution started: executionId={} journeyId={} action={} scheduledAt={}",
                job.id(),
                job.journeyId(),
                job.action(),
                job.scheduledAt());
        try {
            if (!job.publicationId().equals(activePublication(job.journeyId(), false))) {
                finish(job, "JOURNEY_CHANGED");
                return;
            }
            var run = job.runId();
            if (run == null) {
                run =
                        scheduler.openManual(
                                job.journeyId(), job.publicationId(), job.scheduledAt(), job.id());
                jdbc.update(
                        """
                        UPDATE journey_manual_executions SET journey_run_id=? WHERE id=? AND state='RUNNING'
                        """,
                        run.toString(),
                        job.id().toString());
            }
            worker.drainManual(run, job.id());
            finish(
                    job,
                    job.publicationId().equals(activePublication(job.journeyId(), false))
                            ? null
                            : "JOURNEY_CHANGED");
        } catch (
                com.example.cjoagent.layer.application.port.outbound.ProfileIndexPort.Unavailable
                        ex) {
            finish(job, "ES_UNAVAILABLE");
        } catch (RuntimeException ex) {
            log.error("Manual execution failed: executionId={}", job.id(), ex);
            finish(job, "EXECUTION_FAILED");
        }
    }

    private void finish(JourneyManualExecution job, String error) {
        jdbc.update(
                """
                UPDATE journey_manual_executions SET state=?,error_code=?,finished_at=? WHERE id=? AND state='RUNNING'
                """,
                error == null ? "COMPLETED" : "FAILED",
                error,
                Timestamp.from(clock.instant()),
                job.id().toString());
        log.info(
                "Manual execution finished: executionId={} journeyId={} state={} errorCode={}",
                job.id(),
                job.journeyId(),
                error == null ? "COMPLETED" : "FAILED",
                error);
    }

    private UUID activePublication(UUID journey, boolean lock) {
        return jdbc
                .query(
                        "SELECT publication_id,status FROM journeys WHERE id=?"
                                + (lock ? " FOR UPDATE" : ""),
                        (r, i) ->
                                "ACTIVE".equals(r.getString(2))
                                        ? UUID.fromString(r.getString(1))
                                        : null,
                        journey.toString())
                .stream()
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
    }

    private boolean hasClaim(UUID journey) {
        return Boolean.TRUE.equals(
                jdbc.queryForObject(
                        """
                        SELECT EXISTS(SELECT 1 FROM journey_node_profile_status p JOIN journey_runs r ON r.id=p.journey_run_id
                            WHERE r.journey_id=? AND p.status='NOT_SENT' AND p.lease_until>?)
                        """,
                        Boolean.class,
                        journey.toString(),
                        Timestamp.from(clock.instant())));
    }

    private Target target(UUID journey, UUID publication) {
        return jdbc
                .query(
                        """
                        SELECT r.id,r.scheduled_at,SUM(p.node_type IN ('WAIT_DURATION','WAIT_UNTIL_TIME')) AS waiting
                        FROM journey_runs r JOIN journey_node_profile_status p ON p.journey_run_id=r.id
                        WHERE r.journey_id=? AND r.publication_id=? AND p.status='NOT_SENT'
                        GROUP BY r.id,r.scheduled_at ORDER BY r.scheduled_at,r.id LIMIT 1
                        """,
                        (r, i) ->
                                new Target(
                                        uuid(r, "id"),
                                        time(r, "scheduled_at"),
                                        r.getInt("waiting")),
                        journey.toString(),
                        publication.toString())
                .stream()
                .findFirst()
                .orElse(null);
    }

    private JourneyManualExecution latest(UUID journey) {
        return jdbc
                .query(
                        """
                        SELECT * FROM journey_manual_executions WHERE journey_id=?
                        ORDER BY requested_at DESC,id DESC LIMIT 1
                        """,
                        this::read,
                        journey.toString())
                .stream()
                .findFirst()
                .orElse(null);
    }

    private JourneyManualExecution read(ResultSet r, int row) throws SQLException {
        return new JourneyManualExecution(
                uuid(r, "id"),
                uuid(r, "journey_id"),
                uuid(r, "publication_id"),
                uuid(r, "journey_run_id"),
                Action.valueOf(r.getString("action")),
                time(r, "scheduled_at"),
                State.valueOf(r.getString("state")),
                time(r, "requested_at"),
                time(r, "started_at"),
                time(r, "finished_at"),
                r.getString("error_code"));
    }

    private static UUID uuid(ResultSet r, String column) throws SQLException {
        var value = r.getString(column);
        return value == null ? null : UUID.fromString(value);
    }

    private static Instant time(ResultSet r, String column) throws SQLException {
        var value = r.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private static JourneyRequestException conflict(String message) {
        return new JourneyRequestException(
                JourneyRequestException.Kind.CONFLICT, "EXECUTION_CONFLICT", message, Map.of());
    }
}
