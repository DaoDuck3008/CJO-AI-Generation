package com.example.cjopoc.layer.application.port.outbound;

import java.util.List;
import com.example.cjopoc.layer.domain.enum_constant.ActivationNodeType;
import com.example.cjopoc.layer.domain.model.CjoDraft.Outcome;
import com.example.cjopoc.layer.domain.model.DemoResources;
import com.example.cjopoc.layer.domain.model.PromptVersion;
import com.fasterxml.jackson.databind.JsonNode;

public interface CjoGenerationPort {
    Result generate(String description, PromptVersion prompt, DemoResources resources);

    record Result(Outcome status, String name, String segmentKey, List<Node> nodes, List<String> issues) {}

    record Node(
            String key, String previousKey, Boolean previousCheck, ActivationNodeType type,
            String name, String templateKey, JsonNode configuration
    ) {}
}
