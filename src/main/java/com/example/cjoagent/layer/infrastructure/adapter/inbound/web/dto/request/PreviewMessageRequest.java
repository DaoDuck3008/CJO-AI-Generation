package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request;

import java.util.UUID;

public record PreviewMessageRequest(long revision, UUID nodeId, String externalId) {}
