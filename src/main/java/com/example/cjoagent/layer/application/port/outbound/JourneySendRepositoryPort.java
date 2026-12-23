package com.example.cjoagent.layer.application.port.outbound;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.example.cjoagent.layer.domain.model.NodeTask;
import com.example.cjoagent.layer.domain.model.TrackingLink;

public interface JourneySendRepositoryPort {
    /** Nhịp xem lại lần gửi chưa rõ kết quả, vì chỉ sự kiện bên ngoài mới đổi được trạng thái. */
    Duration UNCONFIRMED_RECHECK = Duration.ofMinutes(1);

    record Prepared(
            long connector,
            long template,
            int version,
            String recipient,
            String payload,
            List<TrackingLink> links) {}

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

    /**
     * @param type loại lưu vào journey_events, null khi chỉ dùng để đối soát
     * @param outcome kết quả đối soát, null khi sự kiện không cho biết lần gửi thành hay lỗi
     */
    record DeliveryEvent(
            String sourceEventId,
            String type,
            Outcome outcome,
            String providerRequestId,
            Instant occurredAt) {}

    record Signal(String eventId, boolean matched) {}

    boolean hasOperation(UUID task);

    Dispatch reserve(NodeTask task, Prepared prepared, Instant now);

    void record(UUID attempt, JourneyChannelSenderPort.Result result, Instant now);

    Signal signal(NodeTask task, UUID sourceNode, String type, String expected);

    /** Ghi sự kiện của khách theo token và trả link đã lưu. Token lạ trả rỗng. */
    Optional<TrackingLink> track(String token, TrackingLink.Kind kind, Instant now);

    /** Ghi trạng thái giao tin và đối soát lần gửi chưa rõ kết quả. Lần gửi lạ trả false. */
    boolean recordDelivery(UUID operation, DeliveryEvent event, Instant now);

    UUID testEvent(
            UUID journey,
            UUID run,
            UUID enrollment,
            UUID operation,
            String type,
            String key,
            Instant now);
}
