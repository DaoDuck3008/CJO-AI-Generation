package com.example.cjoagent.layer.application.port.outbound;

import java.util.UUID;

import com.example.cjoagent.layer.application.port.outbound.JourneySendRepositoryPort.Outcome;

public interface JourneyChannelSenderPort {
    Outcome send(UUID attemptId, int attemptNo, JourneySendRepositoryPort.Message message);
}
