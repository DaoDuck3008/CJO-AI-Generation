package com.example.cjoagent.layer.application.port.inbound;

import java.util.List;

import com.example.cjoagent.layer.domain.model.PromptVersion;

public interface PromptVersionUseCase {
    List<PromptVersion> list();

    PromptVersion get(long id);

    PromptVersion create(String version, String content);

    PromptVersion update(long id, String content);

    void delete(long id);

    enum ErrorReason {
        NOT_FOUND,
        CONFLICT
    }

    class PromptException extends RuntimeException {
        private final ErrorReason reason;

        public PromptException(ErrorReason reason, String message) {
            super(message);
            this.reason = reason;
        }

        public ErrorReason reason() {
            return reason;
        }
    }
}
