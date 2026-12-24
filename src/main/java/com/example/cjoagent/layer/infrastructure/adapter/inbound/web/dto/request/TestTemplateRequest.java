package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request;

import com.example.cjoagent.layer.application.service.ChannelResourceService.TemplateInput;

public record TestTemplateRequest(TemplateInput template, String profileId, String recipient) {}
