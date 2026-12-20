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
    private final com.example.cjoagent.layer.application.service.JourneyManualExecutionService
            manual;
    private final JourneySendRepositoryPort sending;
    private final Clock clock;
    private final boolean simulate;

    public JourneyRuntimeController(
            JourneyRuntimeControlService controls,
            com.example.cjoagent.layer.application.service.JourneyManualExecutionService manual,
            JourneySendRepositoryPort sending,
            Clock clock,
            @Value("${cjo.runtime.enabled:false}") boolean simulate) {
        this.controls = controls;
        this.manual = manual;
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
                state.status(),
                state.availableActions(),
                simulate);
    }

    @GetMapping("/executions")
    public com.example.cjoagent.layer.application.service.JourneyManualExecutionService.View
            executionView(@PathVariable UUID id) {
        requireRuntime();
        return manual.view(id);
    }

    @PostMapping("/executions")
    @ResponseStatus(org.springframework.http.HttpStatus.ACCEPTED)
    public com.example.cjoagent.layer.domain.model.JourneyManualExecution execute(
            @PathVariable UUID id, @RequestBody Execute request) {
        requireRuntime();
        return manual.request(id, request.action(), request.scheduledAt(), MDC.get("requestId"));
    }

    @GetMapping("/executions/{executionId}")
    public com.example.cjoagent.layer.domain.model.JourneyManualExecution execution(
            @PathVariable UUID id, @PathVariable UUID executionId) {
        requireRuntime();
        return manual.get(id, executionId);
    }

    private void requireRuntime() {
        if (!simulate) {
            throw JourneyRequestException.missing("RUNTIME_DISABLED", "Runtime Journey chưa bật.");
        }
    }

    public record Execute(
            com.example.cjoagent.layer.domain.model.JourneyManualExecution.Action action,
            java.time.Instant scheduledAt) {}

    @PostMapping("/runtime/actions")
    public JourneyRuntimeState act(@PathVariable UUID id, @RequestBody Control request) {
        return controls.apply(
                id,
                request.publicationId(),
                request.expectedRuntimeRevision(),
                request.action(),
                MDC.get("requestId"));
    }

    @PostMapping("/runs/{runId}/test-events")
    public Map<String, UUID> event(
            @PathVariable UUID id, @PathVariable UUID runId, @RequestBody TestEvent request) {
        if (!simulate) {
            throw JourneyRequestException.missing(
                    "SIMULATION_DISABLED", "Chế độ kiểm thử runtime chưa bật.");
        }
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

    public record RuntimeView(
            UUID publicationId,
            long runtimeRevision,
            String status,
            java.util.List<String> availableActions,
            boolean simulation) {}

    public record Control(
            UUID publicationId,
            Long expectedRuntimeRevision,
            JourneyRuntimeControlService.Action action) {}

    public record TestEvent(
            UUID enrollmentId, UUID operationId, String eventType, String sourceEventId) {}
}
