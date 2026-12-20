package com.example.cjoagent.layer.infrastructure.adapter.outbound.channel;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.example.cjoagent.layer.application.port.outbound.JourneyChannelSenderPort;
import com.example.cjoagent.layer.application.port.outbound.JourneySendRepositoryPort.Message;
import com.example.cjoagent.layer.application.port.outbound.JourneySendRepositoryPort.Outcome;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class JourneyChannelSender implements JourneyChannelSenderPort {
    private final ObjectMapper json;
    private final SimulatedJourneyChannelSender simulated;
    private final ResendEmailSender resend;

    /** Chọn đường gửi đã ghim lúc chuẩn bị. Yêu cầu cũ từ Phase 05 tiếp tục mô phỏng. */
    @Override
    public Result send(UUID attemptId, int attemptNo, Message message) {
        try {
            var payload = json.readTree(message.payload());
            return switch (payload.path("route").path("mode").asText("SIMULATED")) {
                case "SIMULATED" ->
                        Result.simulated(simulated.send(attemptId, attemptNo, message), attemptId);
                case "RESEND" -> resend.send(message, payload);
                default -> new Result(Outcome.FAILED, null, "CHANNEL_PROVIDER_UNSUPPORTED");
            };
        } catch (JsonProcessingException ex) {
            return new Result(Outcome.FAILED, null, "SEND_PAYLOAD_INVALID");
        }
    }
}
