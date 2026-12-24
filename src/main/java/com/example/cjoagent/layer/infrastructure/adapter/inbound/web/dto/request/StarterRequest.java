package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request;

import com.example.cjoagent.layer.domain.enum_constant.ActivationNodeType;
import com.fasterxml.jackson.databind.JsonNode;

public record StarterRequest(ActivationNodeType type, JsonNode configuration) {}
