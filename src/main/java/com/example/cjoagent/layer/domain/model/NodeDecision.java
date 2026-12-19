package com.example.cjoagent.layer.domain.model;

public record NodeDecision(
        JourneyGraph.Edge edge, JourneyGraph.Node next, String reason, String eventId) {}
