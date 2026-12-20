package com.example.cjoagent.layer.application.port.outbound;

import java.time.Instant;
import java.util.*;

import com.example.cjoagent.layer.domain.model.*;

public interface JourneyRuntimeRepositoryPort {
    List<UUID> activeJourneys();

    boolean needsEvaluation(UUID journey, UUID publication, Instant at);

    void prepareScan(UUID journey, Instant now, Instant oldest);

    JourneyGraph graph(UUID runId);

    boolean hasInProgress(UUID journeyId);

    Optional<UUID> finalizedRun(UUID journey, UUID publication, Instant at);

    void recordRun(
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
