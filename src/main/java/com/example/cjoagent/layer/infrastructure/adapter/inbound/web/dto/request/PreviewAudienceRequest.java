package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request;

public record PreviewAudienceRequest(
        long revision, String cursor, String audienceKey, Integer limit) {}
