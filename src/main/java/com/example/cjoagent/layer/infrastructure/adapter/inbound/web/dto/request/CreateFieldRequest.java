package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request;

import com.example.cjoagent.layer.domain.model.CdpField;

public record CreateFieldRequest(String code, String label, CdpField.Type type, boolean required) {}
