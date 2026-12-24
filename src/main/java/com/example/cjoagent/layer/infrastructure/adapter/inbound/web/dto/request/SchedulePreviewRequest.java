package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request;

import java.time.Instant;

public record SchedulePreviewRequest(
        String timeZone, StarterRequest starter, Instant from, Integer limit) {}
