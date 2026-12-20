package com.example.cjoagent.layer.domain.model;

import java.time.Instant;
import java.util.UUID;

public record JourneyManualExecution(
        UUID id,
        UUID journeyId,
        UUID publicationId,
        UUID runId,
        Action action,
        Instant scheduledAt,
        State state,
        Instant requestedAt,
        Instant startedAt,
        Instant finishedAt,
        String errorCode) {
    public enum Action {
        START,
        CONTINUE
    }

    public enum State {
        QUEUED,
        RUNNING,
        COMPLETED,
        FAILED
    }

    public boolean busy() {
        return state == State.QUEUED || state == State.RUNNING;
    }
}
