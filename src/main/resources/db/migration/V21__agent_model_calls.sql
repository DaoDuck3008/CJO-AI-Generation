-- Mỗi dòng là một lần gọi model, kể cả lần lỗi được thử lại.
CREATE TABLE agent_model_calls (
    id CHAR(36) PRIMARY KEY,
    conversation_id CHAR(36) NOT NULL,
    request_id CHAR(36) NOT NULL,
    attempt_no INT NOT NULL,
    round_no INT NOT NULL,
    try_no INT NOT NULL,
    model VARCHAR(128) NOT NULL,
    status VARCHAR(16) NOT NULL,
    finish_reason VARCHAR(64),
    prompt_tokens BIGINT,
    cached_prompt_tokens BIGINT,
    completion_tokens BIGINT,
    duration_ms BIGINT NOT NULL,
    http_status INT,
    error_code VARCHAR(64),
    error_detail VARCHAR(500),
    started_at TIMESTAMP(6) NOT NULL,
    UNIQUE KEY uq_agent_model_call (conversation_id, request_id, attempt_no, round_no, try_no),
    KEY ix_agent_model_call_time (started_at, id),
    CONSTRAINT fk_agent_model_call_turn FOREIGN KEY (conversation_id, request_id)
        REFERENCES agent_turns (conversation_id, request_id),
    CONSTRAINT ck_agent_model_call_status CHECK (
        (status = 'SUCCEEDED' AND error_code IS NULL)
        OR (status = 'FAILED' AND error_code IS NOT NULL)
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- error_detail giữ lỗi gần nhất của lượt, kể cả sau khi thử lại thành công.
ALTER TABLE agent_turns
    ADD COLUMN attempt_count INT NOT NULL DEFAULT 0,
    ADD COLUMN error_detail VARCHAR(500);
