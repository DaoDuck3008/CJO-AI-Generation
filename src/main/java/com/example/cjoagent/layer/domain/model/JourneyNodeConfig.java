package com.example.cjoagent.layer.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.example.cjoagent.layer.domain.enum_constant.ActivationNodeType;

public sealed interface JourneyNodeConfig {
    record Scheduled(Instant startAt) implements JourneyNodeConfig {}

    record Recurring(List<Schedule> schedules, Instant endAt) implements JourneyNodeConfig {}

    record WaitDuration(Integer amount, String unit) implements JourneyNodeConfig {}

    record WaitUntilTime(Instant untilAt) implements JourneyNodeConfig {}

    record CheckCondition(List<ConditionPath> paths) implements JourneyNodeConfig {}

    record CheckInteraction(EventType eventType, SendStatus sendStatus, UUID sourceSendNodeId)
            implements JourneyNodeConfig {}

    record Send(Long connectorId, Long templateId, Integer templateVersion)
            implements JourneyNodeConfig {}

    record Schedule(Instant startAt, Frequency frequency) {}

    record ConditionPath(UUID id, String label, SegmentFilter expression) {}

    enum Frequency {
        DAILY,
        WEEKLY,
        MONTHLY
    }

    enum EventType {
        EMAIL_CLICKED,
        BUSINESS_CONFIRMED,
        SEND_RESULT
    }

    enum SendStatus {
        SUCCESS,
        FAILED
    }

    /** Dùng kiểu node để chọn cấu hình ở cả API và kho lưu trữ. */
    static Class<? extends JourneyNodeConfig> forType(ActivationNodeType type) {
        return switch (type) {
            case SCHEDULED -> Scheduled.class;
            case RECURRING -> Recurring.class;
            case WAIT_DURATION -> WaitDuration.class;
            case WAIT_UNTIL_TIME -> WaitUntilTime.class;
            case CHECK_CONDITION -> CheckCondition.class;
            case CHECK_INTERACTION -> CheckInteraction.class;
            case EMAIL, ZNS -> Send.class;
        };
    }
}
