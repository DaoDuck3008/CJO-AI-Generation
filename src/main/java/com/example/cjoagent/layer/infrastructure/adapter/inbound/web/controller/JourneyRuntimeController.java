package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller;

import java.time.Clock;
import java.util.Map;
import java.util.UUID;

import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import com.example.cjoagent.layer.application.port.outbound.JourneySendRepositoryPort;
import com.example.cjoagent.layer.application.service.JourneyRequestException;
import com.example.cjoagent.layer.application.service.JourneyRuntimeControlService;
import com.example.cjoagent.layer.domain.model.JourneyRuntimeState;

@RestController
@RequestMapping("/api/v1/journeys/{id}")
public class JourneyRuntimeController {
    private final JourneyRuntimeControlService controls;
    private final JourneySendRepositoryPort sending;
    private final Clock clock;
    private final boolean simulate;

    public JourneyRuntimeController(
            JourneyRuntimeControlService controls,
            JourneySendRepositoryPort sending,
            Clock clock,
            @Value("${cjo.runtime.enabled:false}") boolean simulate) {
        this.controls = controls;
        this.sending = sending;
        this.clock = clock;
        this.simulate = simulate;
    }

    @GetMapping("/runtime")
    public RuntimeView runtime(@PathVariable UUID id) {
        var state = controls.state(id);
        return new RuntimeView(
                state.publicationId(),
                state.runtimeRevision(),
                state.enrollmentState(),
                state.executionState(),
                state.availableActions(),
                simulate);
    }

    public record RuntimeView(
            UUID publicationId,
            long runtimeRevision,
            String enrollmentState,
            String executionState,
            java.util.List<String> availableActions,
            boolean simulation) {}

    @PostMapping("/runtime/actions")
    public JourneyRuntimeState act(@PathVariable UUID id, @RequestBody Control request) {
        return controls.apply(
                id,
                request.publicationId(),
                request.expectedRuntimeRevision(),
                request.action(),
                MDC.get("requestId"));
    }

    @PostMapping("/runs/{runId}/enrollments/{enrollmentId}/skip-wait")
    public Map<String, Object> skip(
            @PathVariable UUID id,
            @PathVariable UUID runId,
            @PathVariable UUID enrollmentId,
            @RequestBody Skip request) {
        requireSimulation();
        return controls.skipWait(id, runId, enrollmentId, request.taskId(), MDC.get("requestId"));
    }

    @PostMapping("/runs/{runId}/test-events")
    public Map<String, UUID> event(
            @PathVariable UUID id, @PathVariable UUID runId, @RequestBody TestEvent request) {
        requireSimulation();
        return Map.of(
                "eventId",
                sending.testEvent(
                        id,
                        runId,
                        request.enrollmentId(),
                        request.operationId(),
                        request.eventType(),
                        request.sourceEventId(),
                        clock.instant()));
    }

    private void requireSimulation() {
        if (!simulate) {
            throw JourneyRequestException.missing(
                    "SIMULATION_DISABLED", "Chế độ kiểm thử runtime chưa bật.");
        }
    }

    public record Control(
            UUID publicationId,
            Long expectedRuntimeRevision,
            JourneyRuntimeControlService.Action action) {}

    public record Skip(UUID taskId) {}

    public record TestEvent(
            UUID enrollmentId, UUID operationId, String eventType, String sourceEventId) {}
}
