package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request;

import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;

public record CreateJourneyRequest(
        UUID id, UUID campaignId, CampaignRequest newCampaign, String name, JsonNode graph) {}
