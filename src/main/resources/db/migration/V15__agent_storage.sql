CREATE TABLE agent_conversations (
    id CHAR(36) PRIMARY KEY,
    title VARCHAR(255),
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    KEY ix_agent_conversation_recent (updated_at, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE agent_messages (
    id CHAR(36) PRIMARY KEY,
    conversation_id CHAR(36) NOT NULL,
    sequence_no BIGINT NOT NULL,
    role VARCHAR(16) NOT NULL,
    content MEDIUMTEXT,
    tool_calls JSON,
    tool_call_id VARCHAR(255),
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    UNIQUE KEY uq_agent_message_sequence (conversation_id, sequence_no),
    CONSTRAINT fk_agent_message_conversation FOREIGN KEY (conversation_id)
        REFERENCES agent_conversations (id),
    CONSTRAINT ck_agent_message_shape CHECK (
        (role = 'USER' AND content IS NOT NULL AND tool_calls IS NULL AND tool_call_id IS NULL)
        OR (role = 'ASSISTANT' AND tool_call_id IS NULL
            AND (content IS NOT NULL OR tool_calls IS NOT NULL))
        OR (role = 'TOOL' AND content IS NOT NULL AND tool_calls IS NULL AND tool_call_id IS NOT NULL)
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE agent_proposals (
    id CHAR(36) PRIMARY KEY,
    conversation_id CHAR(36),
    journey_id CHAR(36),
    campaign_id CHAR(36) NOT NULL,
    base_revision BIGINT,
    kind VARCHAR(16) NOT NULL,
    proposal_payload JSON NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    applied_at TIMESTAMP(6) NULL,
    applied_journey_id CHAR(36),
    KEY ix_agent_proposal_conversation (conversation_id, created_at, id),
    KEY ix_agent_proposal_journey (journey_id, created_at, id),
    CONSTRAINT fk_agent_proposal_conversation FOREIGN KEY (conversation_id)
        REFERENCES agent_conversations (id),
    CONSTRAINT fk_agent_proposal_campaign FOREIGN KEY (campaign_id) REFERENCES campaigns (id),
    CONSTRAINT fk_agent_proposal_journey FOREIGN KEY (journey_id) REFERENCES journeys (id),
    CONSTRAINT fk_agent_proposal_applied_journey FOREIGN KEY (applied_journey_id)
        REFERENCES journeys (id),
    CONSTRAINT ck_agent_proposal_target CHECK (
        (kind = 'CREATE' AND journey_id IS NULL AND base_revision IS NULL)
        OR (kind = 'UPDATE' AND journey_id IS NOT NULL AND base_revision IS NOT NULL
            AND base_revision >= 0)
    ),
    CONSTRAINT ck_agent_proposal_status CHECK (
        (status IN ('PENDING', 'REJECTED') AND applied_at IS NULL AND applied_journey_id IS NULL)
        OR (status = 'APPLIED' AND applied_at IS NOT NULL AND applied_journey_id IS NOT NULL
            AND (kind = 'CREATE' OR applied_journey_id = journey_id))
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
