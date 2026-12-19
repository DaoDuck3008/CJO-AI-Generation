package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller;

import java.time.Instant;
import java.util.UUID;

import org.springframework.web.bind.annotation.*;

import com.example.cjoagent.layer.application.service.JourneyRunQueryService;
import com.example.cjoagent.layer.domain.model.JourneyGraph;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/journeys/{id}/runs")
@RequiredArgsConstructor
public class JourneyRunController {
    private final JourneyRunQueryService runs;

    @GetMapping
    public JourneyRunQueryService.Page runs(
            @PathVariable UUID id,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(defaultValue = "0") int offset,
            @RequestParam(defaultValue = "20") int limit) {
        return runs.runs(id, state, from, to, offset, limit);
    }

    @GetMapping("/{runId}")
    public JourneyRunQueryService.Detail detail(@PathVariable UUID id, @PathVariable UUID runId) {
        return runs.detail(id, runId);
    }

    @GetMapping("/{runId}/graph")
    public JourneyGraph graph(@PathVariable UUID id, @PathVariable UUID runId) {
        return runs.graph(id, runId);
    }

    @GetMapping("/{runId}/enrollments")
    public JourneyRunQueryService.Page enrollments(
            @PathVariable UUID id,
            @PathVariable UUID runId,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) UUID node,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int offset,
            @RequestParam(defaultValue = "20") int limit) {
        return runs.enrollments(id, runId, state, node, search, offset, limit);
    }

    @GetMapping("/{runId}/enrollments/{enrollmentId}")
    public JourneyRunQueryService.Timeline timeline(
            @PathVariable UUID id, @PathVariable UUID runId, @PathVariable UUID enrollmentId) {
        return runs.timeline(id, runId, enrollmentId);
    }
}
