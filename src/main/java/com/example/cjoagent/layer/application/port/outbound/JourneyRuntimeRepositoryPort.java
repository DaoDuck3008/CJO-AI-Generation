package com.example.cjoagent.layer.application.port.outbound;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.example.cjoagent.layer.domain.model.*;

public interface JourneyRuntimeRepositoryPort {
    record Publication(UUID journeyId, UUID id, Instant publishedAt, JourneyGraph graph) {}

    record Cursor(UUID journeyId, UUID publicationId, Instant nextDueAt) {}

    List<UUID> uninitialized();

    List<Cursor> due(Instant now);

    Publication publication(UUID id);

    void initialize(Publication publication, Instant firstDue);

    void schedule(
            Cursor cursor,
            List<Instant> expired,
            List<Instant> missed,
            Instant selected,
            Instant next);

    List<JourneyRun> ready(Instant now);

    Optional<JourneyRun> begin(JourneyRun run, Instant now, Instant reclaimAt);

    void stage(JourneyRun run, List<String> profiles);

    void retry(JourneyRun run, Instant retryAt);

    void finalizeEnrollment(JourneyRun run, JourneyGraph.Node starter, Instant now);

    Optional<NodeTask> claim(Instant now, Instant leaseUntil);

    boolean lockClaim(NodeTask task, Instant now);

    boolean defer(
            NodeTask task, Instant until, Instant now, boolean waiting, boolean failedAttempt);

    boolean finish(NodeTask task, NodeDecision decision, Instant now);
}
