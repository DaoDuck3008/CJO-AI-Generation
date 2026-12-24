package com.example.cjoagent.layer.application.service;

import java.util.Arrays;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.example.cjoagent.layer.application.port.outbound.JourneyChannelSenderPort;
import com.example.cjoagent.layer.application.port.outbound.JourneySendRepositoryPort.Message;
import com.example.cjoagent.layer.application.support.SendPayloads;
import com.example.cjoagent.layer.domain.model.ProfileValues.Invalid;

/** Gửi thử một mẫu với dữ liệu của hồ sơ, không tạo lượt chạy Journey. */
@Service
public class TemplateTestService {
    private final ChannelResourceService channels;
    private final SendPayloads payloads;
    private final JourneyChannelSenderPort sender;
    private final String allowedRecipients;

    public TemplateTestService(
            ChannelResourceService channels,
            SendPayloads payloads,
            JourneyChannelSenderPort sender,
            @Value("${resend.allowed_recipients:}") String allowedRecipients) {
        this.channels = channels;
        this.payloads = payloads;
        this.sender = sender;
        this.allowedRecipients = allowedRecipients;
    }

    public record TestResult(String outcome, boolean simulated, String code) {}

    /**
     * Kết nối giả lập trả kết quả mô phỏng. Kết nối thật chỉ gửi tới địa chỉ có trong
     * {@code resend.allowed_recipients}.
     */
    public TestResult send(
            ChannelResourceService.TemplateInput input, String profileId, String recipient) {
        var preview = channels.preview(input, profileId);
        if (preview.values().stream().anyMatch(value -> value.issue() != null)) {
            throw new Invalid("profileId", "Hồ sơ thiếu hoặc sai giá trị của biến trong mẫu.");
        }
        var connection = channels.connection(input.content().connectorId());
        var target = recipient == null ? "" : recipient.strip();
        if (!connection.demo()) {
            if (!ChannelResourceService.liveSupported(connection)) {
                throw new Invalid("connectorId", "Kết nối này chưa hỗ trợ gửi thật.");
            }
            if (Arrays.stream(allowedRecipients.split(","))
                    .map(String::strip)
                    .noneMatch(item -> !item.isEmpty() && item.equalsIgnoreCase(target))) {
                throw new Invalid(
                        "recipient", "Người nhận chưa có trong resend.allowed_recipients.");
            }
        }
        var message =
                new Message(
                        UUID.randomUUID(),
                        connection.id(),
                        target,
                        payloads.encode(
                                preview, input.content().providerTemplateCode(), connection));
        var result = sender.send(UUID.randomUUID(), 1, message);
        return new TestResult(result.outcome().name(), connection.demo(), result.code());
    }
}
