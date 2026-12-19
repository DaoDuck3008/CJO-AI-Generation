ALTER TABLE node_tasks ADD wait_started_at TIMESTAMP(6) NULL;
CREATE TABLE send_operations (
 id CHAR(36) PRIMARY KEY, task_id CHAR(36) NOT NULL UNIQUE, connector_id BIGINT NOT NULL,
 template_id BIGINT NOT NULL, template_version INT NOT NULL, recipient VARCHAR(255) NOT NULL,
 prepared_payload JSON NOT NULL, idempotency_key CHAR(36) NOT NULL UNIQUE,
 state VARCHAR(24) NOT NULL, prepared_at TIMESTAMP(6) NOT NULL,
 FOREIGN KEY (task_id) REFERENCES node_tasks(id)
);
CREATE TABLE send_attempts (
 id CHAR(36) PRIMARY KEY, operation_id CHAR(36) NOT NULL, attempt_no INT NOT NULL,
 connector_id BIGINT NOT NULL, provider_request_id VARCHAR(128), state VARCHAR(24) NOT NULL,
 started_at TIMESTAMP(6) NOT NULL, finished_at TIMESTAMP(6) NULL, result_code VARCHAR(80),
 UNIQUE (operation_id, attempt_no), KEY (connector_id, provider_request_id),
 FOREIGN KEY (operation_id) REFERENCES send_operations(id)
);
CREATE TABLE journey_events (
 id CHAR(36) PRIMARY KEY, enrollment_id CHAR(36) NOT NULL, operation_id CHAR(36) NOT NULL,
 source VARCHAR(32) NOT NULL, source_event_id VARCHAR(128) NOT NULL, event_type VARCHAR(40) NOT NULL,
 occurred_at TIMESTAMP(6) NOT NULL, received_at TIMESTAMP(6) NOT NULL,
 UNIQUE (source, source_event_id), KEY (enrollment_id, event_type, occurred_at),
 FOREIGN KEY (enrollment_id) REFERENCES enrollments(id),
 FOREIGN KEY (operation_id) REFERENCES send_operations(id)
);
CREATE TABLE connector_send_slots (connector_id BIGINT PRIMARY KEY, next_allowed_at TIMESTAMP(6) NOT NULL);
