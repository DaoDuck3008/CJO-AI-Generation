package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.cjoagent.layer.application.port.inbound.CjoDraftUseCase;
import com.example.cjoagent.layer.domain.model.CjoDraft;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/cjo-drafts")
@RequiredArgsConstructor
public class CjoDraftController {
    private final CjoDraftUseCase drafts;

    /**
     * Nhận yêu cầu tạo bản nháp với các ID Segment từ catalog hiện tại.
     * Khi đã vào hàng đợi, trả HTTP 202 và URL theo dõi qua header {@code Location}.
     */
    @PostMapping
    public ResponseEntity<CjoDraftUseCase.Submission> submit(
            @Valid @RequestBody SubmitRequest request) {
        var submission =
                drafts.submit(
                        request.description(),
                        request.campaignId(),
                        request.promptVersionId(),
                        request.segmentIds());
        var path = URI.create("/api/v1/cjo-drafts/" + submission.id());
        if (!submission.queued()) {
            throw new ApiExceptionHandler.QueueUnavailable(submission.id(), path);
        }
        return ResponseEntity.accepted().location(path).body(submission);
    }

    /** Đọc trạng thái sinh, bản xem trước hoặc thông báo lỗi theo UUID bản nháp. */
    @GetMapping("/{id}")
    public CjoDraft get(@PathVariable UUID id) {
        return drafts.get(id);
    }

    /** Lưu các node của bản nháp hợp lệ vào MySQL. Gọi lại trả bản nháp đã xác nhận. */
    @PostMapping("/{id}/confirm")
    public CjoDraft confirm(@PathVariable UUID id) {
        var draft = drafts.confirm(id);
        LocalOperationLog.completed("confirm", "cjo_draft", id);
        return draft;
    }

    public record SubmitRequest(
            @NotBlank @Size(max = 4000) String description,
            UUID campaignId,
            @Positive Long promptVersionId,
            @Size(max = CjoDraftUseCase.MAX_SEGMENT_IDS)
                    List<@NotBlank @Pattern(regexp = "[1-9][0-9]{0,18}") String> segmentIds) {}
}
