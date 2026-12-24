package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller;

import java.util.UUID;

import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.example.cjoagent.layer.application.service.AgentProposalService;
import com.example.cjoagent.layer.domain.model.AgentProposal;
import com.example.cjoagent.layer.domain.model.PageQuery.Direction;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request.ApplyProposalRequest;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request.UpdateProposalRequest;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.support.JourneyGraphRequestReader;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.support.LocalOperationLog;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.support.PageParameters;
import com.fasterxml.jackson.databind.JsonNode;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/agent/proposals")
@RequiredArgsConstructor
public class AgentProposalController {
    private final AgentProposalService proposals;
    private final JourneyGraphRequestReader reader;

    /** Liệt kê đề xuất theo tên Journey và bộ lọc, mới nhất trước. */
    @GetMapping
    public AgentProposalService.Overview list(
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(required = false) AgentProposal.Status status,
            @RequestParam(required = false) AgentProposal.Kind kind,
            @RequestParam(required = false) UUID campaignId,
            @RequestParam(required = false) UUID journeyId) {
        return proposals.search(
                PageParameters.parse(q, page, pageSize, Direction.DESC),
                new AgentProposal.Filter(status, kind, campaignId, journeyId));
    }

    /** Từ chối đề xuất, bản nháp và Journey giữ nguyên. */
    @PostMapping("/{id}/reject")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reject(@PathVariable UUID id) {
        proposals.reject(id);
        LocalOperationLog.completed("reject", "agent-proposal", id);
    }

    /** Đọc graph đề xuất và kết quả kiểm tra hiện hành. */
    @GetMapping("/{id}")
    public AgentProposalService.ProposalView get(@PathVariable UUID id) {
        return proposals.get(id);
    }

    /** Lưu graph người dùng chỉnh, đúng phiên bản đề xuất đang xem. */
    @PutMapping("/{id}")
    public AgentProposalService.ProposalView update(
            @PathVariable UUID id, @RequestBody JsonNode body) {
        var input = reader.read(body, UpdateProposalRequest.class, "");
        if (input == null || input.revision() == null) {
            throw reader.invalidJson("revision", null);
        }
        // Trả 400 ngay khi graph sai định dạng, giống API bản nháp.
        reader.readGraph(input.graph());
        var view = proposals.update(id, input.revision(), input.graph());
        LocalOperationLog.completed("update", "agent-proposal", id);
        return view;
    }

    /** So sánh graph đề xuất với snapshot bản nháp gốc. */
    @GetMapping("/{id}/diff")
    public AgentProposalService.Diff diff(@PathVariable UUID id) {
        return proposals.diff(id);
    }

    /** Áp dụng đề xuất vào bản nháp và trả Journey cùng revision. */
    @PostMapping("/{id}/apply")
    public AgentProposalService.Applied apply(@PathVariable UUID id, @RequestBody JsonNode body) {
        var input = reader.read(body, ApplyProposalRequest.class, "");
        if (input == null || input.revision() == null) {
            throw reader.invalidJson("revision", null);
        }
        return proposals.apply(id, input.revision(), MDC.get("requestId"));
    }
}
