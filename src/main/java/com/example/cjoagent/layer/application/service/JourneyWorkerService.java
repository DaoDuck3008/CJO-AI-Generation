package com.example.cjoagent.layer.application.service;

import java.time.Clock;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.example.cjoagent.layer.application.port.outbound.JourneyRuntimeRepositoryPort;
import com.example.cjoagent.layer.domain.model.JourneyGraph;

@Service
public class JourneyWorkerService {
    private final JourneyRuntimeRepositoryPort runtime;
    private final Clock clock;
    private final Duration lease;

    public JourneyWorkerService(
            JourneyRuntimeRepositoryPort runtime,
            Clock clock,
            @Value("${cjo.runtime.task-lease:PT30S}") Duration lease) {
        this.runtime = runtime;
        this.clock = clock;
        this.lease = lease;
    }

    /** Xử lý tối đa một lô Starter, để việc còn lại cho lần quét kế. */
    public void drain(int limit) {
        for (int slot = 0; slot < limit; slot++) {
            var now = clock.instant();
            var claimed = runtime.claimStarter(now, now.plus(lease));
            if (claimed.isEmpty()) {
                return;
            }
            var task = claimed.get();
            var graph = runtime.publication(task.publicationId()).graph();
            var edge =
                    graph.edges().stream()
                            .filter(
                                    item ->
                                            item.sourceNodeId().equals(task.nodeId())
                                                    && JourneyGraph.NEXT.equals(item.branchKey()))
                            .findFirst()
                            .orElseThrow();
            var next =
                    edge.terminal()
                            ? null
                            : graph.nodes().stream()
                                    .filter(node -> node.id().equals(edge.targetNodeId()))
                                    .findFirst()
                                    .orElseThrow();
            runtime.finishStarter(task, edge, next, clock.instant());
        }
    }
}
