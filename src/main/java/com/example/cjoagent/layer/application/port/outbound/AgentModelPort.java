package com.example.cjoagent.layer.application.port.outbound;

import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;

public interface AgentModelPort {
    Reply complete(List<JsonNode> history);

    record Reply(JsonNode assistantMessage, String finishReason, JsonNode usage) {}
}
