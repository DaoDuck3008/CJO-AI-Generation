package com.example.cjoagent.layer.application.port.outbound;

import java.time.Instant;
import java.util.*;

import com.example.cjoagent.layer.domain.model.*;

public interface JourneyRuntimeRepositoryPort {
    /** Kỳ vừa chốt ghi danh, kèm số hồ sơ khớp và số bỏ qua vì còn lượt cũ. */
    record OpenedRun(UUID id, int matched, int skipped) {}

    List<UUID> activeJourneys();

    boolean needsEvaluation(UUID journey, UUID publication, Instant at);

    void closeExpired(UUID journey, Instant oldest);

    int recoverMissingSteps(UUID journey, Instant now);

    JourneyGraph graph(UUID runId);

    boolean hasInProgress(UUID journeyId);

    Optional<UUID> finalizedRun(UUID journey, UUID publication, Instant at);

    /** Trả rỗng khi kỳ chưa chốt, ví dụ ES lỗi, Journey đã dừng hoặc kỳ đã có người mở. */
    Optional<OpenedRun> recordRun(
            UUID journey,
            UUID publication,
            Instant at,
            JourneyGraph graph,
            List<String> matches,
            String reason,
            Instant now,
            UUID executionId);

    Optional<NodeTask> claim(
            Instant dueCutoff, Instant now, Instant leaseUntil, UUID runId, UUID executionId);

    boolean lockClaim(NodeTask task, Instant now);

    boolean defer(
            NodeTask task, Instant until, Instant now, boolean waiting, boolean failedAttempt);

    boolean finish(NodeTask task, NodeDecision decision, Instant now);
}
