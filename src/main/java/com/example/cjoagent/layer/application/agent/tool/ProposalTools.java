package com.example.cjoagent.layer.application.agent.tool;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.example.cjoagent.layer.application.agent.tool.AgentToolRegistry.Parameter;
import com.example.cjoagent.layer.application.agent.tool.AgentToolRegistry.Tool;
import com.example.cjoagent.layer.application.service.AgentProposalService;
import com.example.cjoagent.layer.domain.model.AgentProposal;
import com.example.cjoagent.layer.domain.model.AgentTurn;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation;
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
                        }),
                new Tool(
                        "get_proposal",
                        "Đọc sơ đồ, phiên bản và cảnh báo hiện tại của một đề xuất trong hội"
                                + " thoại này, gồm cả chỗ người dùng tự sửa.",
                        Map.of("proposalId", Parameter.uuid("ID đề xuất.", true)),
                        input -> {
                            throw new IllegalStateException("Cần ngữ cảnh lượt chat.");
                        }),
                new Tool(
                        "update_proposal",
                        "Sửa đề xuất đang chờ, giữ nguyên ID. Đọc get_proposal trước rồi gửi lại"
                                + " toàn bộ sơ đồ sau khi sửa.",
                        Map.of(
                                "proposalId",
                                Parameter.uuid("ID đề xuất.", true),
                                "revision",
                                Parameter.integer(
                                        "Phiên bản lấy từ get_proposal.", true, 1, Long.MAX_VALUE),
                                "graph",
                                JourneyTools.GRAPH),
                        input -> {
                            throw new IllegalStateException("Cần ngữ cảnh lượt chat.");
                        }));
    }

    Object read(JsonNode input, AgentTurn.Claim claim) {
        var id = UUID.fromString(input.get("proposalId").asText());
        var result = proposals.readForAgent(id, claim);
        var proposal = result.proposal();
        return new ProposalDetail(
                id,
                proposal.revision(),
                proposal.kind(),
                proposal.status(),
                proposals.stale(proposal),
                proposal.payload().get("graph"),
                result.validation().issues().stream().limit(10).toList(),
                url(id));
    }

    Object update(JsonNode input, AgentTurn.Claim claim) {
        var id = UUID.fromString(input.get("proposalId").asText());
        var result =
                proposals.revise(id, input.get("revision").longValue(), input.get("graph"), claim);
        return new ProposalSaved(
                id,
                result.proposal().revision(),
                result.validation().issues().stream().limit(10).toList(),
                url(id));
    }

    private String url(UUID id) {
        return frontendUrl + "/agent/proposals/" + id;
    }

    private record ProposalDetail(
            UUID proposalId,
            long revision,
            AgentProposal.Kind kind,
            AgentProposal.Status status,
            boolean stale,
            JsonNode graph,
            List<JourneyGraphValidation.Issue> issues,
            String proposalUrl) {}

    private record ProposalSaved(
            UUID proposalId,
            long revision,
            List<JourneyGraphValidation.Issue> issues,
            String proposalUrl) {}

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
