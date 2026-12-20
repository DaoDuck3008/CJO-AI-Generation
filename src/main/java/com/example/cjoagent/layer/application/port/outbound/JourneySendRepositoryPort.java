package com.example.cjoagent.layer.application.port.outbound;

import java.time.Instant;
import java.util.UUID;

import com.example.cjoagent.layer.domain.model.NodeTask;

public interface JourneySendRepositoryPort {
    record Prepared(long connector, long template, int version, String recipient, String payload) {}

    enum Outcome {
        ACCEPTED,
        RETRY,
        FAILED,
        UNKNOWN
    }

    enum Action {
        SEND,
        COMPLETE,
        FAIL,
        WAIT,
        LOST_CLAIM
    }

    record Message(UUID idempotencyKey, long connectorId, String recipient, String payload) {}

    record Dispatch(Action action, UUID attemptId, Instant wakeAt, int attemptNo, Message message) {
        public Dispatch(Action action, UUID attemptId, Instant wakeAt, int attemptNo) {
            this(action, attemptId, wakeAt, attemptNo, null);
        }
    }

    record Signal(String eventId, boolean matched) {}

    boolean hasOperation(UUID task);

    Dispatch reserve(NodeTask task, Prepared prepared, Instant now);

    void record(UUID attempt, JourneyChannelSenderPort.Result result, Instant now);

    Signal signal(NodeTask task, UUID sourceNode, String type, String expected);

    UUID testEvent(
            UUID journey,
            UUID run,
            UUID enrollment,
            UUID operation,
            String type,
            String key,
            Instant now);
}
