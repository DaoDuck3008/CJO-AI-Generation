package com.example.cjoagent.layer.application.port.outbound;

import java.util.Optional;
import java.util.UUID;

import com.example.cjoagent.layer.domain.model.JourneyGraph;

public interface JourneyGraphRepositoryPort {
    Optional<JourneyGraph> findGraph(UUID journeyId, JourneyGraph.Kind kind);

    /**
     * Ghi graph đã kiểm tra cho Journey hiện có. Service gọi chịu trách nhiệm kiểm tra revision
     * và quyền thay cấu hình trong cùng giao dịch.
     */
    void replaceGraph(UUID journeyId, JourneyGraph.Kind kind, JourneyGraph graph);
}
