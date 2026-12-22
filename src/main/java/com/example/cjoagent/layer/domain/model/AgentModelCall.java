package com.example.cjoagent.layer.domain.model;

import java.time.Instant;

/** Kết quả một lần gọi model. Số token rỗng khi nhà cung cấp không trả về. */
public record AgentModelCall(
        int roundNo,
        int tryNo,
        String model,
        String finishReason,
        Long promptTokens,
        Long cachedPromptTokens,
        Long completionTokens,
        long durationMs,
        Integer httpStatus,
        String errorCode,
        String errorDetail,
        Instant startedAt) {}
