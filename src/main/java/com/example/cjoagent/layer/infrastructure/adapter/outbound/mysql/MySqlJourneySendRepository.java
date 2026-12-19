package com.example.cjoagent.layer.infrastructure.adapter.outbound.mysql;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.example.cjoagent.layer.application.port.outbound.JourneyRuntimeRepositoryPort;
import com.example.cjoagent.layer.application.port.outbound.JourneySendRepositoryPort;
import com.example.cjoagent.layer.application.service.JourneyRequestException;
import com.example.cjoagent.layer.domain.model.NodeTask;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class MySqlJourneySendRepository implements JourneySendRepositoryPort {
    private final com.example.cjoagent.layer.domain.model.JourneyRetryPolicy retry;
    private final JdbcTemplate jdbc;
    private final JourneyRuntimeRepositoryPort runtime;

    private record Operation(String id, long connector, String state) {}

    private record Attempt(String id, int number, String state, Instant finishedAt) {}

    private record Event(UUID id, String enrollment, String operation, String type) {}

    @Override
    public boolean hasOperation(UUID task) {
        return Boolean.TRUE.equals(
                jdbc.queryForObject(
                        "SELECT EXISTS(SELECT 1 FROM send_operations WHERE task_id=?)",
                        Boolean.class,
                        task.toString()));
    }

    /** Lưu payload một lần và cấp lượt chung theo connector trước khi gọi adapter. */
    @Override
    @Transactional
    public Dispatch reserve(NodeTask task, Prepared prepared, Instant now) {
        if (!runtime.lockClaim(task, now)) {
            return new Dispatch(Action.LOST_CLAIM, null, null, 0);
        }
        var operation =
                jdbc
                        .query(
                                "SELECT id,connector_id,state FROM send_operations WHERE task_id=?"
                                        + " FOR UPDATE",
                                (r, i) ->
                                        new Operation(r.getString(1), r.getLong(2), r.getString(3)),
                                task.id().toString())
                        .stream()
                        .findFirst()
                        .orElse(null);
        if (operation == null) {
            if (prepared == null) {
                throw new IllegalStateException("Thiếu nội dung đã chuẩn bị.");
            }
            var id = UUID.randomUUID().toString();
            jdbc.update(
                    """
                    INSERT INTO send_operations VALUES (?,?,?,?,?,?,?,?,?,?)
                    """,
                    id,
                    task.id().toString(),
                    prepared.connector(),
                    prepared.template(),
                    prepared.version(),
                    prepared.recipient(),
                    prepared.payload(),
                    id,
                    "PREPARED",
                    Timestamp.from(now));
            operation = new Operation(id, prepared.connector(), "PREPARED");
        }
        if ("ACCEPTED".equals(operation.state())) {
            return new Dispatch(Action.COMPLETE, null, null, 0);
        }
        if ("FAILED".equals(operation.state())) {
            return new Dispatch(Action.FAIL, null, null, 0);
        }
        var last = latest(operation.id());
        if (last != null && "IN_FLIGHT".equals(last.state())) {
            // Lease có thể đã hết sau khi yêu cầu ra ngoài. Chỉ đối soát, không cấp lượt gửi mới.
            jdbc.update(
                    "UPDATE send_attempts SET state='UNKNOWN',result_code='LEASE_EXPIRED' WHERE"
                            + " id=?",
                    last.id());
            jdbc.update("UPDATE send_operations SET state='UNKNOWN' WHERE id=?", operation.id());
            return new Dispatch(Action.WAIT, null, now.plusSeconds(5), 0);
        }
        if (last != null && "UNKNOWN".equals(last.state())) {
            return new Dispatch(Action.WAIT, null, now.plusSeconds(5), 0);
        }
        int number = last == null ? 1 : last.number() + 1;
        if (last != null) {
            if (number > retry.delays().size() + 1) {
                jdbc.update("UPDATE send_operations SET state='FAILED' WHERE id=?", operation.id());
                return new Dispatch(Action.FAIL, null, null, 0);
            }
            var retryAt = last.finishedAt().plus(retry.delays().get(last.number() - 1));
            if (retryAt.isAfter(now)) {
                return new Dispatch(Action.WAIT, null, retryAt, 0);
            }
        }
        jdbc.update(
                "INSERT INTO connector_send_slots VALUES (?,?) ON DUPLICATE KEY UPDATE"
                        + " connector_id=connector_id",
                operation.connector(),
                Timestamp.from(now));
        var slot =
                jdbc.queryForObject(
                                "SELECT next_allowed_at FROM connector_send_slots WHERE"
                                        + " connector_id=? FOR UPDATE",
                                Timestamp.class,
                                operation.connector())
                        .toInstant();
        if (slot.isAfter(now)) {
            return new Dispatch(Action.WAIT, null, slot, 0);
        }
        var attempt = UUID.randomUUID();
        jdbc.update(
                "UPDATE connector_send_slots SET next_allowed_at=? WHERE connector_id=?",
                Timestamp.from(now.plus(retry.sendInterval())),
                operation.connector());
        jdbc.update(
                """
                INSERT INTO send_attempts (id,operation_id,attempt_no,connector_id,state,started_at)
                VALUES (?,?,?,?,'IN_FLIGHT',?)
                """,
                attempt.toString(),
                operation.id(),
                number,
                operation.connector(),
                Timestamp.from(now));
        jdbc.update("UPDATE send_operations SET state='IN_FLIGHT' WHERE id=?", operation.id());
        var message =
                jdbc.queryForObject(
                        """
                        SELECT idempotency_key,connector_id,recipient,prepared_payload FROM send_operations WHERE id=?
                        """,
                        (r, i) ->
                                new Message(
                                        UUID.fromString(r.getString(1)),
                                        r.getLong(2),
                                        r.getString(3),
                                        r.getString(4)),
                        operation.id());
        return new Dispatch(Action.SEND, attempt, null, number, message);
    }

    /** Lưu phản hồi vào lịch sử kể cả khi task đã bị dừng. */
    @Override
    @Transactional
    public void record(UUID attempt, Outcome outcome, Instant now) {
        var operation =
                jdbc.queryForObject(
                        "SELECT operation_id FROM send_attempts WHERE id=?",
                        String.class,
                        attempt.toString());
        jdbc.queryForObject(
                "SELECT id FROM send_operations WHERE id=? FOR UPDATE", String.class, operation);
        var state = outcome.name();
        if (jdbc.update(
                        """
                        UPDATE send_attempts SET state=?,finished_at=?,provider_request_id=?,result_code=?
                        WHERE id=? AND state IN ('IN_FLIGHT','UNKNOWN')
                        """,
                        state,
                        Timestamp.from(now),
                        outcome == Outcome.ACCEPTED ? attempt.toString() : null,
                        "SIMULATED_" + state,
                        attempt.toString())
                == 1) {
            jdbc.update("UPDATE send_operations SET state=? WHERE id=?", state, operation);
        }
    }

    private Attempt latest(String operation) {
        return jdbc
                .query(
                        """
                        SELECT id,attempt_no,state,finished_at FROM send_attempts
                        WHERE operation_id=? ORDER BY attempt_no DESC LIMIT 1
                        """,
                        (r, i) ->
                                new Attempt(
                                        r.getString(1),
                                        r.getInt(2),
                                        r.getString(3),
                                        r.getTimestamp(4) == null
                                                ? null
                                                : r.getTimestamp(4).toInstant()),
                        operation)
                .stream()
                .findFirst()
                .orElse(null);
    }

    /** Chỉ xét operation của node nguồn, trong cùng lượt khách và ở bước trước CHECK. */
    @Override
    public Signal signal(NodeTask task, UUID sourceNode, String type, String expected) {
        var operations =
                jdbc.query(
                        """
                        SELECT o.id,o.connector_id,o.state FROM send_operations o JOIN node_tasks t ON t.id=o.task_id
                        WHERE t.enrollment_id=? AND t.node_id=? AND t.step_no<? ORDER BY t.step_no DESC LIMIT 1
                        """,
                        (r, i) -> new Operation(r.getString(1), r.getLong(2), r.getString(3)),
                        task.enrollmentId().toString(),
                        sourceNode.toString(),
                        task.stepNo());
        if (operations.isEmpty()) {
            return new Signal(null, false);
        }
        var operation = operations.getFirst();
        if ("SEND_RESULT".equals(type)) {
            return new Signal(
                    null,
                    "SUCCESS".equals(expected)
                            ? "ACCEPTED".equals(operation.state())
                            : "FAILED".equals(operation.state()));
        }
        var events =
                jdbc.query(
                        """
                        SELECT id FROM journey_events WHERE enrollment_id=? AND operation_id=? AND event_type=?
                        ORDER BY received_at,id LIMIT 1
                        """,
                        (r, i) -> r.getString(1),
                        task.enrollmentId().toString(),
                        operation.id(),
                        type);
        return new Signal(events.isEmpty() ? null : events.getFirst(), !events.isEmpty());
    }

    /** Ghi tín hiệu mô phỏng lặp an toàn và đối soát operation chưa rõ khi có bằng chứng thử. */
    @Override
    @Transactional
    public UUID testEvent(
            UUID journey,
            UUID run,
            UUID enrollment,
            UUID operation,
            String type,
            String key,
            Instant now) {
        if (journey == null
                || run == null
                || enrollment == null
                || operation == null
                || key == null
                || key.isBlank()
                || key.length() > 128
                || type == null
                || !List.of(
                                "EMAIL_CLICKED",
                                "BUSINESS_CONFIRMED",
                                "DELIVERED",
                                "SIMULATED_ACCEPTED",
                                "SIMULATED_RETRY")
                        .contains(type)) {
            throw JourneyRequestException.invalid(
                    "sourceEventId", "Sự kiện mô phỏng không hợp lệ.");
        }
        var operationStates =
                jdbc.query(
                        """
                        SELECT o.state FROM send_operations o JOIN node_tasks t ON t.id=o.task_id
                        JOIN enrollments e ON e.id=t.enrollment_id JOIN journey_runs r ON r.id=e.run_id
                        WHERE r.journey_id=? AND r.id=? AND e.id=? AND o.id=? FOR UPDATE OF o
                        """,
                        (r, i) -> r.getString(1),
                        journey.toString(),
                        run.toString(),
                        enrollment.toString(),
                        operation.toString());
        if (operationStates.isEmpty()) {
            throw JourneyRequestException.missing(
                    "SEND_OPERATION_NOT_FOUND", "Không tìm thấy yêu cầu gửi của lượt khách.");
        }
        var id = UUID.randomUUID();
        jdbc.update(
                """
                INSERT INTO journey_events VALUES (?,?,?,'SIMULATION',?,?,?,?)
                ON DUPLICATE KEY UPDATE id=id
                """,
                id.toString(),
                enrollment.toString(),
                operation.toString(),
                key,
                type,
                Timestamp.from(now),
                Timestamp.from(now));
        var event =
                jdbc.queryForObject(
                        """
                        SELECT id,enrollment_id,operation_id,event_type FROM journey_events
                        WHERE source='SIMULATION' AND source_event_id=? FOR UPDATE
                        """,
                        (r, i) ->
                                new Event(
                                        UUID.fromString(r.getString(1)),
                                        r.getString(2),
                                        r.getString(3),
                                        r.getString(4)),
                        key);
        if (!event.enrollment().equals(enrollment.toString())
                || !event.operation().equals(operation.toString())
                || !event.type().equals(type)) {
            throw conflict("Mã sự kiện đã được dùng cho dữ liệu khác.");
        }
        if (event.id().equals(id) && type.startsWith("SIMULATED_")) {
            var last = latest(operation.toString());
            if (last == null || !"UNKNOWN".equals(last.state())) {
                throw conflict("Lần gửi hiện không chờ đối soát.");
            }
            record(
                    UUID.fromString(last.id()),
                    "SIMULATED_ACCEPTED".equals(type) ? Outcome.ACCEPTED : Outcome.RETRY,
                    now);
        }
        return event.id();
    }

    private JourneyRequestException conflict(String message) {
        return new JourneyRequestException(
                JourneyRequestException.Kind.CONFLICT, "RUNTIME_CONFLICT", message, Map.of());
    }
}
