package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller;

import java.net.URI;
import java.util.List;
import com.example.cjoagent.layer.application.port.inbound.PromptVersionUseCase;
import com.example.cjoagent.layer.application.port.inbound.PromptVersionUseCase.ErrorReason;
import com.example.cjoagent.layer.application.port.inbound.PromptVersionUseCase.PromptException;
import com.example.cjoagent.layer.domain.model.PromptVersion;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/prompt-versions")
@RequiredArgsConstructor
public class PromptVersionController {
    private final PromptVersionUseCase prompts;

    @GetMapping
    public List<PromptVersion> list() {
        return prompts.list();
    }

    @GetMapping("/{id}")
    public PromptVersion get(@PathVariable long id) {
        return prompts.get(id);
    }

    @PostMapping
    public ResponseEntity<PromptVersion> create(@Valid @RequestBody CreatePrompt request) {
        var prompt = prompts.create(request.version(), request.content());
        LocalOperationLog.completed("create", "prompt_version", prompt.id());
        return ResponseEntity.created(URI.create("/api/v1/prompt-versions/" + prompt.id())).body(prompt);
    }

    @PutMapping("/{id}")
    public PromptVersion update(@PathVariable long id, @Valid @RequestBody UpdatePrompt request) {
        var prompt = prompts.update(id, request.content());
        LocalOperationLog.completed("update", "prompt_version", id);
        return prompt;
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        prompts.delete(id);
        LocalOperationLog.completed("delete", "prompt_version", id);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(PromptException.class)
    public ProblemDetail onPromptError(PromptException exception) {
        var status = exception.reason() == ErrorReason.NOT_FOUND ? HttpStatus.NOT_FOUND : HttpStatus.CONFLICT;
        return ProblemDetail.forStatusAndDetail(status, exception.getMessage());
    }

    public record CreatePrompt(
            @NotBlank @Pattern(regexp = "[a-zA-Z0-9][a-zA-Z0-9._-]{0,31}") String version,
            @NotBlank @Size(max = 16000) String content) {}

    public record UpdatePrompt(@NotBlank @Size(max = 16000) String content) {}
}
