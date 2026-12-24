package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request;

import java.util.UUID;

public record PageContextRequest(UUID journeyId, UUID proposalId) {}
