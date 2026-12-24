package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request;

import jakarta.validation.constraints.Size;

public record CreateConversationRequest(@Size(max = 255) String title) {}
