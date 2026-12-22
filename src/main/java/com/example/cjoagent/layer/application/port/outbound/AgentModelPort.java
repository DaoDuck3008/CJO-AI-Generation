package com.example.cjoagent.layer.application.port.outbound;

import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;

public interface AgentModelPort {
    Reply complete(List<JsonNode> history);

    /** Tên model đang cấu hình, dùng khi ghi nhận lần gọi. */
    String model();

    record Reply(JsonNode assistantMessage, String finishReason, JsonNode usage) {}

    /** Lỗi gọi model đã phân loại. Thông báo không chứa khóa hoặc nội dung hội thoại. */
    final class ModelFailure extends RuntimeException {
        private final String code;
        private final boolean retryable;
        private final Integer httpStatus;

        public ModelFailure(
                String code,
                boolean retryable,
                Integer httpStatus,
                String message,
                Throwable cause) {
            super(message, cause);
            this.code = code;
            this.retryable = retryable;
            this.httpStatus = httpStatus;
        }

        public Integer httpStatus() {
            return httpStatus;
        }

        public String code() {
            return code;
        }

        public boolean retryable() {
            return retryable;
        }
    }
}
