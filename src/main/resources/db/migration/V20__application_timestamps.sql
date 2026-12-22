-- Ứng dụng ghi mọi mốc thời gian. Bỏ giá trị mặc định để câu lệnh thiếu mốc báo lỗi ngay.
ALTER TABLE agent_conversations
    MODIFY created_at TIMESTAMP(6) NOT NULL,
    MODIFY updated_at TIMESTAMP(6) NOT NULL;
ALTER TABLE agent_messages MODIFY created_at TIMESTAMP(6) NOT NULL;
ALTER TABLE agent_proposals MODIFY created_at TIMESTAMP(6) NOT NULL;
ALTER TABLE agent_turns
    MODIFY created_at TIMESTAMP(6) NOT NULL,
    MODIFY updated_at TIMESTAMP(6) NOT NULL;
ALTER TABLE audit_log MODIFY occurred_at TIMESTAMP(6) NOT NULL;
ALTER TABLE journeys
    MODIFY created_at TIMESTAMP(6) NOT NULL,
    MODIFY updated_at TIMESTAMP(6) NOT NULL;
ALTER TABLE profile_imports MODIFY created_at TIMESTAMP(6) NOT NULL;
