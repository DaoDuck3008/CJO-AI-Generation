package com.example.cjoagent.layer.domain.model;

import java.util.List;
import java.util.UUID;

import com.example.cjoagent.layer.domain.enum_constant.ActivationNodeCategory;
import com.example.cjoagent.layer.domain.enum_constant.ActivationNodeType;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;

import lombok.Builder;

public record CjoDraft(
        UUID id,
        UUID campaignId,
        long promptVersionId,
        String description,
        Status status,
        Preview preview,
        String error) {
    public enum Status {
        PENDING,
        RUNNING,
        READY_FOR_REVIEW,
        NEEDS_INPUT,
        UNSUPPORTED,
        FAILED,
        DRAFT,
        CONFIRMED
    }

    public enum Outcome {
        GENERATED,
        NEEDS_INPUT,
        UNSUPPORTED
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Builder
    public record Preview(
            Outcome modelStatus,
            String segmentKey,
            ActivationRequest activationRequest,
            List<NodeRequest> nodeRequests,
            String issue,
            GenerationUsage usage,
            List<String> segmentIds) {
        public Preview(
                Outcome modelStatus,
                String segmentKey,
                ActivationRequest activationRequest,
                List<NodeRequest> nodeRequests,
                String issue,
                GenerationUsage usage) {
            this(modelStatus, segmentKey, activationRequest, nodeRequests, issue, usage, null);
        }

        public Preview withUsage(GenerationUsage updatedUsage) {
            return Preview.builder()
                    .modelStatus(modelStatus)
                    .segmentKey(segmentKey)
                    .activationRequest(activationRequest)
                    .nodeRequests(nodeRequests)
                    .issue(issue)
                    .usage(updatedUsage)
                    .segmentIds(segmentIds)
                    .build();
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record GenerationUsage(
            String model,
            Integer promptTokens,
            Integer completionTokens,
            Integer totalTokens,
            JsonNode details) {}

    public record ActivationRequest(
            UUID campaignId, String name, UUID activationTypeId, boolean hasDataSource) {}

    public record NodeRequest(String nodeKey, UUID referenceId, NodeBody body) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record NodeBody(
            UUID activationId,
            String name,
            ActivationNodeCategory category,
            ActivationNodeType type,
            @JsonInclude(JsonInclude.Include.ALWAYS) UUID previousId,
            @JsonInclude(JsonInclude.Include.ALWAYS) Boolean previousCheck,
            UUID connectorId,
            UUID credentialId,
            UUID emailTemplateId,
            String znsTemplateId,
            JsonNode configuration,
            boolean hasDataSource) {}
}
