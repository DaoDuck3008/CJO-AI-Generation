package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.response;

import java.util.List;

import com.example.cjoagent.layer.domain.model.JourneyGraph.Edge;

public record JourneyGraphResponse(
        String timeZone,
        List<Long> segmentIds,
        List<JourneyNodeResponse> nodes,
        List<Edge> edges) {}
