ALTER TABLE journeys ADD enrollment_state VARCHAR(16) NOT NULL DEFAULT 'CLOSED',
 ADD execution_state VARCHAR(16) NOT NULL DEFAULT 'STOPPED',
 ADD runtime_revision BIGINT NOT NULL DEFAULT 0;
UPDATE journeys SET enrollment_state='OPEN', execution_state='RUNNING' WHERE status='PUBLISHED';
