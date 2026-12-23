package com.example.cjoagent.layer.domain.model;

import java.time.Instant;
import java.util.UUID;

/**
 * @param bypassWait khách đang đứng ở bước chờ này khi người vận hành bấm cho qua
 */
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
        UUID executionId,
        boolean bypassWait) {}
