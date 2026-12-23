package com.example.cjoagent.layer.application.service;

import java.time.Clock;
import java.time.Duration;
import java.util.EnumMap;
import java.util.UUID;

import org.slf4j.event.Level;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.example.cjoagent.layer.application.port.outbound.JourneyRuntimeRepositoryPort;
import com.example.cjoagent.layer.domain.model.NodeTask;
import com.example.cjoagent.layer.domain.model.StepOutcome;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class JourneyWorkerService {
    private final JourneyRuntimeRepositoryPort runtime;
    private final JourneyNodeExecutionService execution;
    private final Clock clock;
    private final Duration lease;
    private volatile boolean stopping;

    public JourneyWorkerService(
            JourneyRuntimeRepositoryPort runtime,
            JourneyNodeExecutionService execution,
            Clock clock,
            @Value("${cjo.runtime.task-lease:PT60S}") Duration lease) {
        this.runtime = runtime;
        this.execution = execution;
        this.clock = clock;
        this.lease = lease;
    }

    /** Chạy các bước đến hạn cho tới khi hết việc. Nhiều instance có thể gọi cùng lúc. */
    public void drain() {
        drain(null, null);
    }

    public void drainManual(UUID runId, UUID executionId) {
        drain(runId, executionId);
    }

    /** Ngừng nhận bước định kỳ khi ứng dụng tắt. Bước đang chạy vẫn được hoàn tất. */
    public void stop() {
        stopping = true;
    }

    private void drain(UUID runId, UUID executionId) {
        var dueCutoff = clock.instant();
        var outcomes = new EnumMap<StepOutcome, Integer>(StepOutcome.class);
        try {
            while (executionId != null || !stopping) {
                var now = clock.instant();
                var claimed = runtime.claim(dueCutoff, now, now.plus(lease), runId, executionId);
                if (claimed.isEmpty()) {
                    return;
                }
                outcomes.merge(execute(claimed.get()), 1, Integer::sum);
            }
        } finally {
            report(outcomes, Duration.between(dueCutoff, clock.instant()).toMillis());
        }
    }

    private StepOutcome execute(NodeTask task) {
        try {
            return execution.execute(task, runtime.graph(task.runId()));
        } catch (RuntimeException ex) {
            if (task.executionId() != null) {
                throw ex;
            }
            log.error(
                    "Step execution failed: taskId={} enrollmentId={} failureCount={}",
                    task.id(),
                    task.enrollmentId(),
                    task.failureCount(),
                    ex);
            return execution.retryUnexpected(task, ex);
        }
    }

    /** Lượt trống không ghi log. Lượt chỉ xem lại lần gửi chờ đối soát ghi ở mức DEBUG. */
    private void report(EnumMap<StepOutcome, Integer> outcomes, long durationMs) {
        int processed = outcomes.values().stream().mapToInt(Integer::intValue).sum();
        if (processed == 0) {
            return;
        }
        int unconfirmed = outcomes.getOrDefault(StepOutcome.UNCONFIRMED, 0);
        log.atLevel(processed == unconfirmed ? Level.DEBUG : Level.INFO)
                .log(
                        "Worker finished: processed={} advanced={} waiting={} retrying={}"
                                + " unconfirmed={} failed={} lostClaim={} durationMs={}",
                        processed,
                        outcomes.getOrDefault(StepOutcome.ADVANCED, 0),
                        outcomes.getOrDefault(StepOutcome.WAITING, 0),
                        outcomes.getOrDefault(StepOutcome.RETRYING, 0),
                        unconfirmed,
                        outcomes.getOrDefault(StepOutcome.FAILED, 0),
                        outcomes.getOrDefault(StepOutcome.LOST_CLAIM, 0),
                        durationMs);
    }
}
