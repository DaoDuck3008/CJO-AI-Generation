package com.example.cjopoc.layer.application.port.inbound;

import java.util.UUID;
import com.example.cjopoc.layer.domain.model.CjoDraft;

public interface CjoDraftUseCase {
    Submission submit(String description, UUID campaignId, Long promptVersionId);

    CjoDraft get(UUID id);

    CjoDraft confirm(UUID id);

    record Submission(UUID id, boolean queued) {}

    enum ErrorReason { NOT_FOUND, INVALID_INPUT, NOT_CONFIRMABLE }

    class DraftException extends RuntimeException {
        private final ErrorReason reason;

        public DraftException(ErrorReason reason, String message) {
            super(message);
            this.reason = reason;
        }

        public ErrorReason reason() {
            return reason;
        }
    }
}
