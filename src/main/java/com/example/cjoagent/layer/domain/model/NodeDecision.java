package com.example.cjoagent.layer.domain.model;

/**
 * @param detail phần làm rõ mã lý do khi bước lỗi, không chứa giá trị trong hồ sơ
 */
public record NodeDecision(
        JourneyGraph.Edge edge,
        JourneyGraph.Node next,
        String reason,
        String detail,
        String eventId) {}
