package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller;

import java.net.URI;
import java.util.List;
import java.util.UUID;
import com.example.cjoagent.layer.application.port.inbound.CjoDraftUseCase;
import com.example.cjoagent.layer.application.port.inbound.CjoDraftUseCase.DraftException;
import com.example.cjoagent.layer.domain.model.CjoDraft;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/cjo-drafts")
@RequiredArgsConstructor
public class CjoDraftController {
    private final CjoDraftUseCase drafts;

    @PostMapping
    public ResponseEntity<CjoDraftUseCase.Submission> submit(@Valid @RequestBody SubmitRequest request) {
        var submission = drafts.submit(request.description(), request.campaignId(), request.promptVersionId(),
                request.segmentIds());
        var path = URI.create("/api/v1/cjo-drafts/" + submission.id());
        var status = submission.queued() ? HttpStatus.ACCEPTED : HttpStatus.SERVICE_UNAVAILABLE;

        return ResponseEntity.status(status).location(path).body(submission);
    }

    @GetMapping("/{id}")
    public CjoDraft get(@PathVariable UUID id) {
        return drafts.get(id);
    }

    @PostMapping("/{id}/confirm")
    public CjoDraft confirm(@PathVariable UUID id) {
        var draft = drafts.confirm(id);
        LocalOperationLog.completed("confirm", "cjo_draft", id);
        return draft;
    }

    @ExceptionHandler(DraftException.class)
    public ProblemDetail onDraftError(DraftException exception) {
        var status = switch (exception.reason()) {
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case INVALID_INPUT -> HttpStatus.BAD_REQUEST;
            case NOT_CONFIRMABLE -> HttpStatus.CONFLICT;
        };
        return ProblemDetail.forStatusAndDetail(status, exception.getMessage());
    }

    public record SubmitRequest(
            @NotBlank @Size(max = 4000) String description,
            UUID campaignId,
            @Positive Long promptVersionId,
            @Size(max = CjoDraftUseCase.MAX_SEGMENT_IDS) List<@NotNull UUID> segmentIds) {
    }
}
