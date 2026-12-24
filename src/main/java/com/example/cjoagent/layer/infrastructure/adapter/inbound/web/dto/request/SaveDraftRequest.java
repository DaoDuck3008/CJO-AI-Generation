package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request;

import com.fasterxml.jackson.databind.JsonNode;

public record SaveDraftRequest(Long revision, JsonNode graph) {}
