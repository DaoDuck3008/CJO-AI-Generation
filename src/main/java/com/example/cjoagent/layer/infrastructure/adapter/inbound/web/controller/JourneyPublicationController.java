package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller;

import java.util.UUID;

import org.slf4j.MDC;
import org.springframework.web.bind.annotation.*;

import com.example.cjoagent.layer.application.service.JourneyPublicationService;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request.PreviewAudienceRequest;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request.PreviewMessageRequest;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request.PublishJourneyRequest;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/journeys/{id}")
@RequiredArgsConstructor
public class JourneyPublicationController {
    private final JourneyPublicationService publications;

    @PostMapping("/preview/audience")
    public JourneyPublicationService.Audience audience(
            @PathVariable UUID id, @RequestBody PreviewAudienceRequest request) {
        return publications.previewAudience(
                id,
                request.revision(),
                request.cursor(),
                request.audienceKey(),
                request.limit() == null ? 20 : request.limit());
    }

    @PostMapping("/preview/message")
    public JourneyPublicationService.MessagePreview message(
            @PathVariable UUID id, @RequestBody PreviewMessageRequest request) {
        return publications.previewMessage(
                id, request.revision(), request.nodeId(), request.externalId());
    }

    @PostMapping("/publish")
    public JourneyPublicationService.Published publish(
            @PathVariable UUID id, @RequestBody PublishJourneyRequest request) {
        return publications.publish(id, request.revision(), MDC.get("requestId"));
    }

    @GetMapping("/published")
    public JourneyPublicationService.Published published(@PathVariable UUID id) {
        return publications.published(id);
    }
}
