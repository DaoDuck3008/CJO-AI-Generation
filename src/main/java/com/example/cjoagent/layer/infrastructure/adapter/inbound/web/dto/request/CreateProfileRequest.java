package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request;

import java.util.Map;

public record CreateProfileRequest(String externalId, Map<String, String> attributes) {}
