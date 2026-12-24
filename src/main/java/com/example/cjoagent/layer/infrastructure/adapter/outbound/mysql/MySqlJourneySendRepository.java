package com.example.cjoagent.layer.infrastructure.adapter.outbound.mysql;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.example.cjoagent.layer.application.exception.JourneyRequestException;
import com.example.cjoagent.layer.application.port.outbound.*;
import com.example.cjoagent.layer.domain.model.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.*;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class MySqlJourneySendRepository implements JourneySendRepositoryPort {
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final JourneyRuntimeRepositoryPort runtime;
    private final JourneyRetryPolicy retry;

    private record Operation(UUID id, String state, Message message, ArrayNode attempts) {}

    @Override
    public boolean hasOperation(UUID task) {
        return Boolean.TRUE.equals(
                jdbc.queryForObject(
                        "SELECT EXISTS(SELECT 1 FROM send_operations WHERE task_id=?)",
                        Boolean.class,
                        task.toString()));
    }

    /** Chuẩn bị một lần và ghi dấu mỗi lần gọi trực tiếp vào operation trước khi ra adapter. */
    @Override
    @Transactional
    public Dispatch reserve(NodeTask task, Prepared prepared, Instant now) {
        if (!runtime.lockClaim(task, now)) {
            return new Dispatch(Action.LOST_CLAIM, null, null, 0);
        }
        var op = load("task_id", task.id());
        if (op == null) {
            if (prepared == null) {
                throw new IllegalStateException("Thiếu dữ liệu gửi.");
            }
            var id = UUID.randomUUID();
            jdbc.update(
                    """
                    INSERT INTO send_operations (id,task_id,connector_id,template_id,template_version,recipient,
                        prepared_payload,idempotency_key,state,prepared_at,attempts)
                    VALUES (?,?,?,?,?,?,?,?,'PREPARED',?,JSON_ARRAY())
                    """,
                    id.toString(),
                    task.id().toString(),
                    prepared.connector(),
                    prepared.template(),
                    prepared.version(),
                    prepared.recipient(),
                    prepared.payload(),
                    id.toString(),
                    Timestamp.from(now));
            for (var link : prepared.links()) {
                jdbc.update(
                        """
                        INSERT INTO tracking_links (id,token,operation_id,kind,target_url,created_at)
                        VALUES (?,?,?,?,?,?)
                        """,
                        UUID.randomUUID().toString(),
                        link.token(),
                        id.toString(),
                        link.kind().name(),
                        link.targetUrl(),
                        Timestamp.from(now));
            }
            op = load("id", id);
        }
        if ("ACCEPTED".equals(op.state())) {
            return new Dispatch(Action.COMPLETE, null, null, 0);
        }
        if ("FAILED".equals(op.state())) {
            return new Dispatch(Action.FAIL, null, null, 0);
        }
        if ("IN_FLIGHT".equals(op.state())) {
            var last = last(op);
            last.put("state", "UNKNOWN");
            last.put("resultCode", "LEASE_EXPIRED");
            save(op, Outcome.UNKNOWN.name());
            return new Dispatch(Action.WAIT, null, now.plus(UNCONFIRMED_RECHECK), 0);
        }
        if ("UNKNOWN".equals(op.state())) {
            return new Dispatch(Action.WAIT, null, now.plus(UNCONFIRMED_RECHECK), 0);
        }
        int number = op.attempts().size() + 1;
        if (number > retry.delays().size() + 1) {
            save(op, Outcome.FAILED.name());
            return new Dispatch(Action.FAIL, null, null, 0);
        }
        if ("RETRY".equals(op.state())) {
            var retryAt =
                    Instant.parse(last(op).path("finishedAt").asText())
                            .plus(retry.delays().get(number - 2));
            if (retryAt.isAfter(now)) {
                return new Dispatch(Action.WAIT, null, retryAt, 0);
            }
        }
        var attempt = UUID.randomUUID();
        op.attempts()
                .addObject()
                .put("id", attempt.toString())
                .put("attemptNo", number)
                .put("state", "IN_FLIGHT")
                .put("startedAt", now.toString());
        save(op, "IN_FLIGHT");
        return new Dispatch(Action.SEND, attempt, null, number, op.message());
    }

    /** Phản hồi cập nhật đúng lần gọi, kể cả khi Journey đã dừng. */
    @Override
    @Transactional
    public void record(UUID attempt, JourneyChannelSenderPort.Result result, Instant now) {
        var id =
                jdbc
                        .query(
                                """
                                SELECT id FROM send_operations WHERE JSON_SEARCH(attempts,'one',?,NULL,'$[*].id') IS NOT NULL
                                """,
                                (r, i) -> UUID.fromString(r.getString(1)),
                                attempt.toString())
                        .stream()
                        .findFirst()
                        .orElseThrow();
        record(load("id", id), attempt, result, now);
    }

    private void record(
            Operation op, UUID attempt, JourneyChannelSenderPort.Result result, Instant now) {
        var last = last(op);
        var outcome = result.outcome();
        if (last.path("id").asText().equals(attempt.toString())
                && List.of("IN_FLIGHT", "UNKNOWN").contains(last.path("state").asText())) {
            last.put("state", outcome.name())
                    .put("finishedAt", now.toString())
                    .put("resultCode", result.code());
            if (result.providerRequestId() != null) {
                last.put("providerRequestId", result.providerRequestId());
            }
            var exhausted =
                    outcome == Outcome.RETRY
                            && last.path("attemptNo").asInt() > retry.delays().size();
            save(op, exhausted ? Outcome.FAILED.name() : outcome.name());
        }
    }

    @Override
    public Signal signal(NodeTask task, UUID sourceNode, String type, String expected) {
        var operations =
                jdbc.queryForList(
                        """
                        SELECT o.id,o.state FROM send_operations o JOIN journey_node_profile_status p ON p.id=o.task_id
                        WHERE p.enrollment_id=? AND p.node_id=? AND p.step_no<? ORDER BY p.step_no DESC LIMIT 1
                        """,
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
                    ("SUCCESS".equals(expected) ? "ACCEPTED" : "FAILED")
                            .equals(operation.get("state")));
        }
        var events =
                jdbc.queryForList(
                        """
                        SELECT id FROM journey_events WHERE enrollment_id=? AND operation_id=? AND event_type=?
                        ORDER BY received_at,id LIMIT 1
                        """,
                        String.class,
                        task.enrollmentId().toString(),
                        operation.get("id"),
                        type);
        return new Signal(events.isEmpty() ? null : events.getFirst(), !events.isEmpty());
    }

    /** Mỗi lần gửi giữ lần mở và lần bấm đầu tiên. Bấm nút cũng tính là đã mở vì ảnh có thể bị chặn. */
    @Override
    @Transactional
    public Optional<TrackingLink> track(String token, TrackingLink.Kind kind, Instant now) {
        // Khóa lần gửi để ảnh và nút mở cùng lúc không gây deadlock khi ghi sự kiện.
        var rows =
                jdbc.queryForList(
                        """
                        SELECT l.operation_id,l.target_url,p.enrollment_id FROM tracking_links l
                        JOIN send_operations o ON o.id=l.operation_id
                        JOIN journey_node_profile_status p ON p.id=o.task_id
                        WHERE l.token=? AND l.kind=? FOR UPDATE OF o
                        """,
                        token,
                        kind.name());
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        var row = rows.getFirst();
        var enrollment = row.get("enrollment_id").toString();
        var operation = row.get("operation_id").toString();
        linkEvent(enrollment, operation, "view:", "VIEWED", now);
        if (kind == TrackingLink.Kind.CLICK) {
            linkEvent(enrollment, operation, "click:", "CLICKED", now);
        }
        return Optional.of(new TrackingLink(kind, token, (String) row.get("target_url")));
    }

    private void linkEvent(
            String enrollment, String operation, String prefix, String type, Instant now) {
        jdbc.update(
                """
                INSERT INTO journey_events
                    (id,enrollment_id,operation_id,source,source_event_id,event_type,occurred_at,received_at)
                VALUES (?,?,?,'LINK',?,?,?,?) ON DUPLICATE KEY UPDATE id=id
                """,
                UUID.randomUUID().toString(),
                enrollment,
                operation,
                prefix + operation,
                type,
                Timestamp.from(now),
                Timestamp.from(now));
    }

    /** Chỉ lần gọi còn IN_FLIGHT hoặc UNKNOWN đổi trạng thái, nên webhook lặp hay trễ vô hại. */
    @Override
    @Transactional
    public boolean recordDelivery(UUID operation, DeliveryEvent event, Instant now) {
        var op = load("id", operation);
        if (op == null) {
            return false;
        }
        if (event.type() != null) {
            jdbc.update(
                    """
                    INSERT INTO journey_events
                        (id,enrollment_id,operation_id,source,source_event_id,event_type,occurred_at,received_at)
                    SELECT ?,p.enrollment_id,o.id,'RESEND',?,?,?,? FROM send_operations o
                    JOIN journey_node_profile_status p ON p.id=o.task_id WHERE o.id=?
                    ON DUPLICATE KEY UPDATE id=journey_events.id
                    """,
                    UUID.randomUUID().toString(),
                    event.sourceEventId(),
                    event.type(),
                    Timestamp.from(event.occurredAt()),
                    Timestamp.from(now),
                    operation.toString());
        }
        if (event.outcome() != null && List.of("IN_FLIGHT", "UNKNOWN").contains(op.state())) {
            var code =
                    event.outcome() == Outcome.ACCEPTED ? "RESEND_ACCEPTED" : "RESEND_SEND_FAILED";
            record(
                    op,
                    UUID.fromString(last(op).path("id").asText()),
                    new JourneyChannelSenderPort.Result(
                            event.outcome(), event.providerRequestId(), code),
                    now);
        }
        return true;
    }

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
        if (operation == null
                || enrollment == null
                || key == null
                || key.isBlank()
                || key.length() > 128
                || type == null
                || !Set.of(
                                "VIEWED",
                                "CLICKED",
                                "DELIVERED",
                                "SIMULATED_ACCEPTED",
                                "SIMULATED_RETRY")
                        .contains(type)) {
            throw JourneyRequestException.invalid(
                    "sourceEventId", "Sự kiện mô phỏng không hợp lệ.");
        }
        var belongs =
                jdbc.queryForObject(
                        """
                        SELECT EXISTS(SELECT 1 FROM send_operations o JOIN journey_node_profile_status p ON p.id=o.task_id
                        JOIN journey_runs r ON r.id=p.journey_run_id WHERE r.journey_id=? AND r.id=? AND p.enrollment_id=? AND o.id=?)
                        """,
                        Boolean.class,
                        journey.toString(),
                        run.toString(),
                        enrollment.toString(),
                        operation.toString());
        if (!Boolean.TRUE.equals(belongs)) {
            throw JourneyRequestException.missing(
                    "SEND_OPERATION_NOT_FOUND", "Không tìm thấy yêu cầu gửi của lượt khách.");
        }
        var op = load("id", operation);
        if (!isSimulated(op)) {
            throw conflict("Sự kiện giả lập chỉ dùng cho lần gửi mô phỏng.");
        }
        var id = UUID.randomUUID();
        jdbc.update(
                """
                INSERT INTO journey_events VALUES (?,?,?,'SIMULATION',?,?,?,?) ON DUPLICATE KEY UPDATE id=id
                """,
                id.toString(),
                enrollment.toString(),
                operation.toString(),
                key,
                type,
                Timestamp.from(now),
                Timestamp.from(now));
        var event =
                jdbc.queryForMap(
                        """
                        SELECT id,enrollment_id,operation_id,event_type FROM journey_events
                        WHERE source='SIMULATION' AND source_event_id=? FOR UPDATE
                        """,
                        key);
        if (!operation.toString().equals(event.get("operation_id"))
                || !enrollment.toString().equals(event.get("enrollment_id"))
                || !type.equals(event.get("event_type"))) {
            throw conflict("Mã sự kiện đã dùng cho dữ liệu khác.");
        }
        var eventId = UUID.fromString(event.get("id").toString());
        if (eventId.equals(id) && type.startsWith("SIMULATED_")) {
            if (!"UNKNOWN".equals(op.state())) {
                throw conflict("Yêu cầu gửi hiện không chờ đối soát.");
            }
            var attempt = UUID.fromString(last(op).path("id").asText());
            var outcome = "SIMULATED_ACCEPTED".equals(type) ? Outcome.ACCEPTED : Outcome.RETRY;
            record(op, attempt, JourneyChannelSenderPort.Result.simulated(outcome, attempt), now);
        }
        return eventId;
    }

    private boolean isSimulated(Operation operation) {
        try {
            return "SIMULATED"
                    .equals(
                            json.readTree(operation.message().payload())
                                    .path("route")
                                    .path("mode")
                                    .asText("SIMULATED"));
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            return false;
        }
    }

    private Operation load(String column, UUID key) {
        String where = "id".equals(column) ? "id=?" : "task_id=?";
        return jdbc
                .query(
                        """
                        SELECT id,state,idempotency_key,connector_id,recipient,prepared_payload,attempts
                        FROM send_operations WHERE
                        """
                                + where
                                + " FOR UPDATE",
                        (r, i) -> {
                            try {
                                var entries = (ArrayNode) json.readTree(r.getString("attempts"));
                                var list = new ArrayList<com.fasterxml.jackson.databind.JsonNode>();
                                entries.forEach(list::add);
                                list.sort(
                                        Comparator.comparingInt(a -> a.path("attemptNo").asInt()));
                                var ordered = json.createArrayNode().addAll(list);
                                return new Operation(
                                        UUID.fromString(r.getString(1)),
                                        r.getString(2),
                                        new Message(
                                                UUID.fromString(r.getString(3)),
                                                r.getLong(4),
                                                r.getString(5),
                                                r.getString(6)),
                                        ordered);
                            } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
                                throw new IllegalStateException("Không đọc được lịch sử gửi.", ex);
                            }
                        },
                        key.toString())
                .stream()
                .findFirst()
                .orElse(null);
    }

    private ObjectNode last(Operation op) {
        return (ObjectNode) op.attempts().get(op.attempts().size() - 1);
    }

    private void save(Operation op, String state) {
        jdbc.update(
                "UPDATE send_operations SET state=?,attempts=? WHERE id=?",
                state,
                op.attempts().toString(),
                op.id().toString());
    }

    private JourneyRequestException conflict(String message) {
        return new JourneyRequestException(
                JourneyRequestException.Kind.CONFLICT, "RUNTIME_CONFLICT", message, Map.of());
    }
}
