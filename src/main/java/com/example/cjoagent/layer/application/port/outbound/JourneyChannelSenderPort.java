package com.example.cjoagent.layer.application.port.outbound;

import java.util.UUID;

import com.example.cjoagent.layer.application.port.outbound.JourneySendRepositoryPort.Outcome;

public interface JourneyChannelSenderPort {
    record Result(Outcome outcome, String providerRequestId, String code) {
        public static Result simulated(Outcome outcome, UUID attemptId) {
            return new Result(
                    outcome,
                    outcome == Outcome.ACCEPTED ? attemptId.toString() : null,
                    "SIMULATED_" + outcome.name());
        }
    }

    Result send(UUID attemptId, int attemptNo, JourneySendRepositoryPort.Message message);
}
