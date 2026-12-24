package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request;

import com.example.cjoagent.layer.domain.model.JourneyGraphValidation.Mode;
import com.fasterxml.jackson.databind.JsonNode;

public record ValidateGraphRequest(Mode mode, JsonNode graph) {}
