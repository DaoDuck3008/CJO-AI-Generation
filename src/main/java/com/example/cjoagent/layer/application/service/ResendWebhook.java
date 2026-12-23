package com.example.cjoagent.layer.application.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.example.cjoagent.layer.application.port.outbound.JourneySendRepositoryPort;
import com.example.cjoagent.layer.application.port.outbound.JourneySendRepositoryPort.DeliveryEvent;
import com.example.cjoagent.layer.application.port.outbound.JourneySendRepositoryPort.Outcome;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

/** Xác thực webhook Resend theo chữ ký Svix rồi ghi trạng thái giao tin của lần gửi. */
@Slf4j
@Service
public class ResendWebhook {
    /** Tag gắn vào email khi gửi để webhook chỉ đúng lần gửi. */
    public static final String OPERATION_TAG = "operation_id";

    private static final Duration TOLERANCE = Duration.ofMinutes(5);
    private static final int MAX_EVENT_ID = 128;

    private final byte[] key;
    private final JourneySendRepositoryPort sending;
    private final ObjectMapper json;
    private final Clock clock;

    public ResendWebhook(
            @Value("${RESEND_WEBHOOK_SECRET:${resend.webhook:}}") String secret,
            JourneySendRepositoryPort sending,
            ObjectMapper json,
            Clock clock) {
        this.key = key(secret.strip());
        this.sending = sending;
        this.json = json;
        this.clock = clock;
    }

    public enum Status {
        /** Đã xử lý, hoặc sự kiện không cần xử lý. Resend không gửi lại. */
        DONE,
        UNAUTHORIZED,
        MALFORMED
    }

    /** Nhận nội dung gốc vì chữ ký tính trên từng byte. Sự kiện lặp không đổi kết quả đã ghi. */
    public Status receive(String id, String timestamp, String signatures, byte[] body) {
        var now = clock.instant();
        if (!verified(id, timestamp, signatures, body, now)) {
            return Status.UNAUTHORIZED;
        }
        JsonNode event;
        try {
            event = json.readTree(body);
        } catch (IOException ex) {
            return Status.MALFORMED;
        }
        var type = event.path("type").asText();
        var stored = storedType(type);
        var outcome = outcome(type);
        var operation = operation(event);
        if ((stored == null && outcome == null) || operation == null) {
            return Status.DONE;
        }
        var emailId = event.path("data").path("email_id").asText(null);
        var known =
                sending.recordDelivery(
                        operation,
                        new DeliveryEvent(id, stored, outcome, emailId, occurredAt(event, now)),
                        now);
        if (!known) {
            log.info("Bỏ qua webhook Resend của lần gửi không có tại đây: type={}", type);
        }
        return Status.DONE;
    }

    private boolean verified(
            String id, String timestamp, String signatures, byte[] body, Instant now) {
        // không có key thì dừng luôn
        if (key == null
                || id == null
                || id.isBlank()
                || id.length() > MAX_EVENT_ID
                || timestamp == null
                || signatures == null) {
            return false;
        }
        try {
            var sentAt = Instant.ofEpochSecond(Long.parseLong(timestamp));
            if (sentAt.isBefore(now.minus(TOLERANCE)) || sentAt.isAfter(now.plus(TOLERANCE))) {
                return false;
            }
        } catch (NumberFormatException | java.time.DateTimeException ex) {
            return false;
        }
        var expected = sign(id, timestamp, body);
        // Khi đổi secret, Svix gửi nhiều chữ ký trong một header.
        for (var signature : signatures.split(" ")) {
            if (signature.startsWith("v1,")
                    && MessageDigest.isEqual(
                            expected, signature.substring(3).getBytes(StandardCharsets.UTF_8))) {
                return true;
            }
        }
        return false;
    }

    private byte[] sign(String id, String timestamp, byte[] body) {
        try {
            var mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            mac.update((id + "." + timestamp + ".").getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encode(mac.doFinal(body));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Không tạo được chữ ký webhook.", ex);
        }
    }

    /** Thiếu secret hoặc secret sai dạng thì app vẫn chạy và từ chối mọi webhook. */
    private static byte[] key(String secret) {
        if (secret.isEmpty()) {
            return null;
        }
        try {
            var decoded = Base64.getDecoder().decode(secret.replaceFirst("^whsec_", ""));
            if (decoded.length > 0) {
                return decoded;
            }
        } catch (IllegalArgumentException ignored) {
            // Báo chung bên dưới, không ghi giá trị secret.
        }
        log.error("Webhook secret của Resend sai định dạng, mọi webhook sẽ bị từ chối.");
        return null;
    }

    private static String storedType(String type) {
        return switch (type) {
            case "email.delivered" -> "DELIVERED";
            case "email.bounced" -> "BOUNCED";
            case "email.delivery_delayed" -> "DELIVERY_DELAYED";
            case "email.complained" -> "COMPLAINED";
            case "email.suppressed" -> "SUPPRESSED";
            case "email.failed" -> "SEND_FAILED";
            default -> null;
        };
    }

    private static Outcome outcome(String type) {
        return switch (type) {
            case "email.sent", "email.delivered" -> Outcome.ACCEPTED;
            case "email.failed" -> Outcome.FAILED;
            default -> null;
        };
    }

    private static UUID operation(JsonNode event) {
        try {
            return UUID.fromString(event.path("data").path("tags").path(OPERATION_TAG).asText());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static Instant occurredAt(JsonNode event, Instant fallback) {
        try {
            return OffsetDateTime.parse(event.path("created_at").asText()).toInstant();
        } catch (DateTimeParseException ex) {
            return fallback;
        }
    }
}
