package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.response;

import java.util.UUID;

import com.example.cjoagent.layer.domain.enum_constant.ActivationNodeType;
import com.example.cjoagent.layer.domain.model.JourneyGraph.Position;

public record JourneyNodeResponse(
        UUID id, ActivationNodeType type, String label, Position position, Object configuration) {}
