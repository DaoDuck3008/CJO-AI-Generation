package com.example.cjoagent.layer.domain.model;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.example.cjoagent.layer.domain.enum_constant.ActivationNodeType;

public record JourneyGraph(Metadata metadata, List<Node> nodes, List<Edge> edges) {
    public static final String DEFAULT_TIME_ZONE = "Asia/Ho_Chi_Minh";
    public static final String NEXT = "NEXT";
    public static final String TRUE = "TRUE";
    public static final String FALSE = "FALSE";
    public static final String NOT_MATCHING = "NOT_MATCHING";

    public enum Kind {
        DRAFT,
        PUBLISHED
    }

    public record Metadata(
            String timeZone, List<Long> segmentIds, Map<Long, SegmentFilter> segmentSnapshots) {
        public Metadata {
            if (timeZone == null) {
                timeZone = DEFAULT_TIME_ZONE;
            }
        }
    }

    public record Node(
            UUID id,
            ActivationNodeType type,
            String label,
            Position position,
            JourneyNodeConfig configuration) {}

    public record Position(double x, double y) {}

    public record Edge(UUID sourceNodeId, String branchKey, UUID targetNodeId, boolean terminal) {}
}
