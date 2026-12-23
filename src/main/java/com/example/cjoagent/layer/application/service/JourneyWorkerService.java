package com.example.cjoagent.layer.application.service;

import java.time.Clock;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.example.cjoagent.layer.application.port.outbound.JourneyRuntimeRepositoryPort;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class JourneyWorkerService {
    private final JourneyRuntimeRepositoryPort runtime;
    private final JourneyNodeExecutionService execution;
    private final Clock clock;
    private final Duration lease;

    public JourneyWorkerService(
            JourneyRuntimeRepositoryPort runtime,
            JourneyNodeExecutionService execution,
            Clock clock,
            @Value("${cjo.runtime.task-lease:PT30S}") Duration lease) {
        this.runtime = runtime;
        this.execution = execution;
        this.clock = clock;
        this.lease = lease;
    }

    /** Chạy các bước đến hạn trong lượt quét hiện tại. */
    public void drain() {
        drain(null, null);
    }

    public void drainManual(java.util.UUID runId, java.util.UUID executionId) {
        drain(runId, executionId);
    }

    private void drain(java.util.UUID runId, java.util.UUID executionId) {
        var dueCutoff = clock.instant();
        while (true) {
            var now = clock.instant();
            var claimed = runtime.claim(dueCutoff, now, now.plus(lease), runId, executionId);
            if (claimed.isEmpty()) {
                return;
            }
            var task = claimed.get();
            try {
                execution.execute(task, runtime.graph(task.runId()), executionId != null);
            } catch (RuntimeException ex) {
                if (executionId != null) {
                    throw ex;
                }
                log.error(
                        "Step execution failed: taskId={} enrollmentId={}",
                        task.id(),
                        task.enrollmentId(),
                        ex);
            }
        }
    }
}
