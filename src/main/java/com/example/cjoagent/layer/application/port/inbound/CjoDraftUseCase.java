package com.example.cjoagent.layer.application.port.inbound;

import java.util.List;
import java.util.UUID;

import com.example.cjoagent.layer.domain.model.CjoDraft;

public interface CjoDraftUseCase {
    int MAX_SEGMENT_IDS = 20;

    Submission submit(
            String description, UUID campaignId, Long promptVersionId, List<String> segmentIds);

    CjoDraft get(UUID id);

    CjoDraft confirm(UUID id);

    record Submission(UUID id, boolean queued) {}

    enum ErrorReason {
        NOT_FOUND,
        INVALID_INPUT,
        NOT_CONFIRMABLE
    }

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
