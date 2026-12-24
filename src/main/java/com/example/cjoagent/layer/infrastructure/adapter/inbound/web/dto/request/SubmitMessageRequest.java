package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SubmitMessageRequest(
        @NotNull UUID requestId,
        @NotBlank @Size(max = 8000) String content,
        PageContextRequest pageContext) {}
