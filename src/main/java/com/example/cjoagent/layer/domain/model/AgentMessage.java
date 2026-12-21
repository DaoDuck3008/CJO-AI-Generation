package com.example.cjoagent.layer.domain.model;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;

public record AgentMessage(
        UUID id,
        UUID conversationId,
        long sequenceNo,
        Role role,
        String content,
        JsonNode toolCalls,
        String toolCallId,
        Instant createdAt) {
    public enum Role {
        USER,
        ASSISTANT,
        TOOL
    }

    public record Entry(Role role, String content, JsonNode toolCalls, String toolCallId) {}
}
