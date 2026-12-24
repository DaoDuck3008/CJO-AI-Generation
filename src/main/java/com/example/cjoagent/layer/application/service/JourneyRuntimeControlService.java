package com.example.cjoagent.layer.application.service;

import java.sql.Timestamp;
import java.time.Clock;
import java.util.*;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.cjoagent.layer.application.exception.JourneyRequestException;
import com.example.cjoagent.layer.domain.model.JourneyRuntimeState;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class JourneyRuntimeControlService {
    public enum Action {
        PAUSE,
        RESUME,
        STOP
    }

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public JourneyRuntimeState state(UUID journey) {
        return read(journey, false);
    }

    /** Tạm ngừng hoặc tiếp tục; dừng hẳn cũng đóng từng bước còn chờ để cho phép phát hành mới. */
    @Transactional
    public JourneyRuntimeState apply(
            UUID journey, UUID publication, Long revision, Action action, String requestId) {
        var state = read(journey, true);
        if (action == null
                || revision == null
                || revision != state.runtimeRevision()
                || !Objects.equals(publication, state.publicationId())
                || !state.availableActions().contains(action.name())) {
            throw new JourneyRequestException(
                    JourneyRequestException.Kind.CONFLICT,
                    "RUNTIME_CONFLICT",
                    "Trạng thái Journey đã đổi hoặc thao tác không khả dụng.",
                    Map.of());
        }
        var key = journey.toString();
        var now = Timestamp.from(clock.instant());
        if (action == Action.STOP) {
            jdbc.update(
                    """
                    UPDATE journey_node_profile_status p JOIN journey_runs r ON r.id=p.journey_run_id
                    SET p.status='CANCELLED',p.reason_code='JOURNEY_STOPPED',p.claim_token=NULL,p.lease_until=NULL,p.processed_at=?
                    WHERE r.journey_id=? AND (p.status='NOT_SENT' OR (p.status='SENT' AND p.next_node_id IS NOT NULL
                      AND NOT EXISTS(SELECT 1 FROM (SELECT enrollment_id,step_no FROM journey_node_profile_status) x
                      WHERE x.enrollment_id=p.enrollment_id AND x.step_no>p.step_no)))
                    """,
                    now,
                    key);
            jdbc.update(
                    """
                    UPDATE journey_runs SET state='CLOSED',closed_reason='STOP' WHERE journey_id=? AND state='RETRY_PENDING'
                    """,
                    key);
        }
        jdbc.update(
                "UPDATE journeys SET status=?,runtime_revision=runtime_revision+1,updated_at=?"
                        + " WHERE id=?",
                action == Action.RESUME ? "ACTIVE" : "INACTIVE",
                now,
                key);
        jdbc.update(
                "INSERT INTO audit_log(journey_id,action,publication_id,request_id,occurred_at)"
                        + " VALUES (?,?,?,?,?)",
                key,
                action.name(),
                publication.toString(),
                Objects.toString(requestId, "runtime"),
                now);
        return read(journey, false);
    }

    private JourneyRuntimeState read(UUID journey, boolean lock) {
        return jdbc
                .query(
                        "SELECT publication_id,runtime_revision,status FROM journeys WHERE id=?"
                                + (lock ? " FOR UPDATE" : ""),
                        (r, i) -> {
                            var id = r.getString(1);
                            var state = r.getString(3);
                            var actions =
                                    switch (state) {
                                        case "ACTIVE" -> List.of("PAUSE", "STOP");
                                        case "INACTIVE" -> List.of("RESUME", "STOP");
                                        default -> List.<String>of();
                                    };
                            return new JourneyRuntimeState(
                                    id == null ? null : UUID.fromString(id),
                                    r.getLong(2),
                                    state,
                                    actions);
                        },
                        journey.toString())
                .stream()
                .findFirst()
                .orElseThrow(
                        () ->
                                JourneyRequestException.missing(
                                        "JOURNEY_NOT_FOUND", "Không tìm thấy Journey."));
    }
}
