package com.example.cjoagent.layer.domain.model;

import java.time.Instant;
import java.util.UUID;

public record AgentConversation(UUID id, String title, Instant createdAt, Instant updatedAt) {}
