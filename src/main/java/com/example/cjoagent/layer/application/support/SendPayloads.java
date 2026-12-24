package com.example.cjoagent.layer.application.support;

import java.util.Objects;

import org.springframework.stereotype.Component;

import com.example.cjoagent.layer.application.service.ChannelResourceService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

/** Dựng payload gửi dùng chung cho node Journey và thao tác gửi thử. */
@Component
@RequiredArgsConstructor
public class SendPayloads {
    private final ObjectMapper json;
    private final JourneyEmailSettings emailSettings;

    /** Ghim nội dung đã điền và đường gửi suy ra từ cấu hình kết nối. */
    public String encode(
            ChannelResourceService.Preview preview,
            String templateCode,
            ChannelResourceService.Connection connection) {
        try {
            var payload = json.createObjectNode();
            payload.set("content", json.valueToTree(preview));
            payload.put("templateCode", templateCode);
            var route = payload.putObject("route");
            if (connection.demo()) {
                route.put("mode", "SIMULATED");
            } else if (ChannelResourceService.liveSupported(connection)) {
                route.put("mode", "RESEND")
                        .put("from", emailSettings.from())
                        .put(
                                "secretRef",
                                Objects.toString(connection.secretRef(), "RESEND_API_KEY"));
            } else {
                route.put("mode", "UNSUPPORTED");
            }
            return json.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Không thể lưu nội dung gửi.", ex);
        }
    }
}
