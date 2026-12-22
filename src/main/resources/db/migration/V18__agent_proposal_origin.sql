ALTER TABLE agent_proposals
    ADD COLUMN origin_request_id CHAR(36),
    ADD COLUMN origin_tool_call_id VARCHAR(255),
    ADD COLUMN applied_revision BIGINT,
    ADD UNIQUE KEY uq_agent_proposal_origin (conversation_id, origin_request_id, origin_tool_call_id);
