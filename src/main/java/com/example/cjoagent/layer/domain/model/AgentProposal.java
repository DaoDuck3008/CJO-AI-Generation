package com.example.cjoagent.layer.domain.model;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;

public record AgentProposal(
        UUID id,
        UUID conversationId,
        UUID journeyId,
        UUID campaignId,
        Long baseRevision,
        Kind kind,
        JsonNode payload,
        Status status,
        Instant createdAt,
        Instant appliedAt,
        UUID appliedJourneyId,
        Long appliedRevision,
        long revision) {
    public record Summary(
            UUID id,
            String name,
            String campaignName,
            Kind kind,
            Status status,
            int warningCount,
            Instant createdAt) {}

    /** Dòng trong trang quản lý. stale cho biết bản nháp đã đổi sau khi tạo đề xuất sửa. */
    public record Entry(
            UUID id,
            UUID conversationId,
            UUID journeyId,
            UUID campaignId,
            String name,
            String campaignName,
            Kind kind,
            Status status,
            Long baseRevision,
            boolean stale,
            int warningCount,
            Instant createdAt,
            Instant appliedAt) {}

    /** Điều kiện lọc, giá trị rỗng nghĩa là không lọc. */
    public record Filter(Status status, Kind kind, UUID campaignId, UUID journeyId) {}

    public enum Kind {
        CREATE,
        UPDATE
    }

    public enum Status {
        PENDING,
        APPLIED,
        REJECTED
    }

    public record Draft(
            UUID conversationId,
            UUID journeyId,
            UUID campaignId,
            Long baseRevision,
            Kind kind,
            JsonNode payload) {}
}
