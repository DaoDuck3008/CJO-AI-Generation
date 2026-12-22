package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller;

import java.util.UUID;

import org.slf4j.MDC;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.cjoagent.layer.application.agent.AgentProposalService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/agent/proposals")
@RequiredArgsConstructor
public class AgentProposalController {
    private final AgentProposalService proposals;

    /** Đọc graph đề xuất và kết quả kiểm tra hiện hành. */
    @GetMapping("/{id}")
    public AgentProposalService.ProposalView get(@PathVariable UUID id) {
        return proposals.get(id);
    }

    /** So sánh graph đề xuất với snapshot bản nháp gốc. */
    @GetMapping("/{id}/diff")
    public AgentProposalService.Diff diff(@PathVariable UUID id) {
        return proposals.diff(id);
    }

    /** Áp dụng đề xuất vào bản nháp và trả Journey cùng revision. */
    @PostMapping("/{id}/apply")
    public AgentProposalService.Applied apply(@PathVariable UUID id) {
        return proposals.apply(id, MDC.get("requestId"));
    }
}
