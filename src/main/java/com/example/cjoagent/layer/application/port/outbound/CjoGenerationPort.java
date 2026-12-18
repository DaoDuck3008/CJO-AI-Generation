package com.example.cjoagent.layer.application.port.outbound;

import java.util.List;

import com.example.cjoagent.layer.domain.enum_constant.ActivationNodeType;
import com.example.cjoagent.layer.domain.model.CjoDraft.GenerationUsage;
import com.example.cjoagent.layer.domain.model.CjoDraft.Outcome;
import com.example.cjoagent.layer.domain.model.JourneyResourceCatalog;
import com.example.cjoagent.layer.domain.model.PromptVersion;
import com.fasterxml.jackson.databind.JsonNode;

public interface CjoGenerationPort {
    Result generate(String description, PromptVersion prompt, JourneyResourceCatalog resources);

    record Result(
            Outcome status,
            String name,
            String segmentKey,
            List<Node> nodes,
            List<String> issues,
            GenerationUsage usage,
            Boolean useAllSegments) {
        public Result(
                Outcome status,
                String name,
                String segmentKey,
                List<Node> nodes,
                List<String> issues) {
            this(status, name, segmentKey, nodes, issues, null);
        }

        public Result(
                Outcome status,
                String name,
                String segmentKey,
                List<Node> nodes,
                List<String> issues,
                GenerationUsage usage) {
            this(status, name, segmentKey, nodes, issues, usage, null);
        }
    }

    class GenerationException extends IllegalArgumentException {
        private final GenerationUsage usage;

        public GenerationException(String message, GenerationUsage usage) {
            super(message);
            this.usage = usage;
        }

        public GenerationUsage usage() {
            return usage;
        }
    }

    record Node(
            String key,
            String previousKey,
            Boolean previousCheck,
            ActivationNodeType type,
            String name,
            String templateKey,
            JsonNode configuration) {}
}
