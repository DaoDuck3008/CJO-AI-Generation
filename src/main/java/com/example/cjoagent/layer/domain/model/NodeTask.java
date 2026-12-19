package com.example.cjoagent.layer.domain.model;

import java.util.UUID;

public record NodeTask(
        UUID id,
        UUID journeyId,
        UUID publicationId,
        UUID enrollmentId,
        long stepNo,
        UUID nodeId,
        UUID claimToken) {}
