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

    /** Nhận một lô việc giới hạn để một tác vụ lỗi không chặn các khách khác. */
    public void drain(int limit) {
        for (int slot = 0; slot < limit; slot++) {
            var now = clock.instant();
            var claimed = runtime.claim(now, now.plus(lease));
            if (claimed.isEmpty()) {
                return;
            }
            var task = claimed.get();
            try {
                execution.execute(task, runtime.publication(task.publicationId()).graph());
            } catch (RuntimeException ex) {
                log.error(
                        "Không thực thi được task {} của lượt {}",
                        task.id(),
                        task.enrollmentId(),
                        ex);
            }
        }
    }
}
