package com.example.cjoagent.layer.infrastructure.adapter.outbound.channel;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.example.cjoagent.layer.application.port.outbound.JourneyChannelSenderPort;
import com.example.cjoagent.layer.application.port.outbound.JourneySendRepositoryPort.Outcome;

@Component
public class SimulatedJourneyChannelSender implements JourneyChannelSenderPort {
    private final Outcome first;

    public SimulatedJourneyChannelSender(
            @Value("${cjo.runtime.simulated-outcome:ACCEPTED}") Outcome first) {
        this.first = first;
    }

    /** Trả kịch bản mô phỏng; lỗi tạm thời ở lần đầu sẽ phục hồi ở lần sau. */
    @Override
    public Outcome send(
            UUID attemptId,
            int attemptNo,
            com.example.cjoagent.layer.application.port.outbound.JourneySendRepositoryPort.Message
                    message) {
        return first == Outcome.RETRY && attemptNo > 1 ? Outcome.ACCEPTED : first;
    }
}
