package com.example.cjoagent.layer.application.agent.tool;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.example.cjoagent.layer.application.agent.AgentProposalService;
import com.example.cjoagent.layer.application.agent.tool.AgentToolRegistry.Parameter;
import com.example.cjoagent.layer.application.agent.tool.AgentToolRegistry.Tool;
import com.example.cjoagent.layer.domain.model.AgentTurn;
import com.fasterxml.jackson.databind.JsonNode;

@Component
public class ProposalTools {
    private final AgentProposalService proposals;
    private final String frontendUrl;

    public ProposalTools(
            AgentProposalService proposals, @Value("${cjo.frontend-url}") String frontendUrl) {
        this.proposals = proposals;
        this.frontendUrl = frontendUrl.replaceAll("/+$", "");
    }

    /** Công bố cấu trúc đề xuất; ngữ cảnh lượt được worker cung cấp. */
    List<Tool> definitions() {
        return List.of(
                new Tool(
                        "propose_journey",
                        "Lưu graph đề xuất sau khi tra tài nguyên và xác nhận thông tin cần thiết.",
                        Map.of(
                                "kind",
                                Parameter.choice(
                                        "Tạo mới hoặc chỉnh sửa.", true, "CREATE", "UPDATE"),
                                "graph",
                                JourneyTools.GRAPH,
                                "campaignId",
                                Parameter.uuid("Campaign cho CREATE.", false),
                                "name",
                                Parameter.text("Tên Journey cho CREATE.", 255),
                                "journeyId",
                                Parameter.uuid("Journey cho UPDATE.", false),
                                "baseRevision",
                                Parameter.integer(
                                        "Revision bản nháp cho UPDATE.", false, 0, Long.MAX_VALUE)),
                        input -> {
                            throw new IllegalStateException("Cần ngữ cảnh lượt chat.");
                        }));
    }

    Object propose(JsonNode input, AgentTurn.Claim claim, String callId) {
        var result = proposals.propose(input, claim, callId);
        String proposalUrl = frontendUrl + "/agent/proposals/" + result.proposal().id();
        return Map.of(
                "proposalId",
                result.proposal().id(),
                "kind",
                result.proposal().kind(),
                "status",
                result.proposal().status(),
                "issues",
                result.validation().issues().stream().limit(10).toList(),
                "proposalUrl",
                proposalUrl,
                "comparisonUrl",
                proposalUrl + "/compare");
    }
}
