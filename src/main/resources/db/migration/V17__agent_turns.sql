CREATE TABLE agent_turns (
    conversation_id CHAR(36) NOT NULL,
    request_id CHAR(36) NOT NULL,
    user_message_id CHAR(36) NOT NULL,
    user_sequence BIGINT NOT NULL,
    page_journey_id CHAR(36),
    status VARCHAR(16) NOT NULL,
    claim_token CHAR(36),
    lease_until TIMESTAMP(6) NULL,
    assistant_message_id CHAR(36),
    error_code VARCHAR(64),
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    active_conversation_id CHAR(36) GENERATED ALWAYS AS
        (CASE WHEN status = 'PROCESSING' THEN conversation_id ELSE NULL END) VIRTUAL,
    PRIMARY KEY (conversation_id, request_id),
    UNIQUE KEY uq_agent_turn_active (active_conversation_id),
    UNIQUE KEY uq_agent_turn_user (user_message_id),
    KEY ix_agent_turn_claim (status, lease_until, created_at, conversation_id, request_id),
    KEY ix_agent_turn_latest (conversation_id, user_sequence),
    CONSTRAINT fk_agent_turn_conversation FOREIGN KEY (conversation_id)
        REFERENCES agent_conversations (id),
    CONSTRAINT fk_agent_turn_user FOREIGN KEY (user_message_id) REFERENCES agent_messages (id),
    CONSTRAINT fk_agent_turn_assistant FOREIGN KEY (assistant_message_id) REFERENCES agent_messages (id),
    CONSTRAINT ck_agent_turn_state CHECK (
        (status = 'PROCESSING' AND assistant_message_id IS NULL AND error_code IS NULL
            AND ((claim_token IS NULL AND lease_until IS NULL)
                OR (claim_token IS NOT NULL AND lease_until IS NOT NULL)))
        OR (status = 'COMPLETED' AND assistant_message_id IS NOT NULL AND error_code IS NULL
            AND claim_token IS NULL AND lease_until IS NULL)
        OR (status = 'FAILED' AND assistant_message_id IS NULL AND error_code IS NOT NULL
            AND claim_token IS NULL AND lease_until IS NULL)
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
