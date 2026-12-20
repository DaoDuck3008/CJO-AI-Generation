package com.example.cjoagent.layer.domain.model;

import java.time.Instant;
import java.util.UUID;

public record NodeTask(
        UUID id,
        UUID journeyId,
        UUID runId,
        UUID enrollmentId,
        long stepNo,
        UUID nodeId,
        UUID claimToken,
        String profileId,
        Instant waitStartedAt,
        int failureCount,
        UUID executionId) {}
