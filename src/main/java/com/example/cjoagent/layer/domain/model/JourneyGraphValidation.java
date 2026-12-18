package com.example.cjoagent.layer.domain.model;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public record JourneyGraphValidation(
        boolean valid, List<Issue> issues, Map<UUID, UUID> interactionSources) {
    public enum Mode {
        DRAFT,
        PUBLISH
    }

    public enum Severity {
        WARNING,
        ERROR
    }

    public record Issue(
            String code,
            String message,
            Severity severity,
            UUID nodeId,
            String branchKey,
            String path) {}
}
