CREATE TABLE node_tasks (
    id CHAR(36) PRIMARY KEY,
    enrollment_id CHAR(36) NOT NULL,
    step_no BIGINT NOT NULL,
    node_id CHAR(36) NOT NULL,
    node_type VARCHAR(32) NOT NULL,
    state VARCHAR(24) NOT NULL,
    due_at TIMESTAMP(6) NOT NULL,
    lease_until TIMESTAMP(6) NULL,
    claim_token CHAR(36),
    failure_count INT NOT NULL DEFAULT 0,
    UNIQUE KEY uq_task_step (enrollment_id, step_no),
    KEY ix_task_due (state, due_at, id),
    KEY ix_task_lease (state, lease_until, id),
    FOREIGN KEY (enrollment_id) REFERENCES enrollments(id)
);

CREATE TABLE node_transitions (
    id CHAR(36) PRIMARY KEY,
    task_id CHAR(36) NOT NULL UNIQUE,
    from_node_id CHAR(36) NOT NULL,
    branch_key VARCHAR(36),
    to_node_id CHAR(36),
    outcome VARCHAR(24) NOT NULL,
    reason_code VARCHAR(40),
    evidence JSON,
    decided_at TIMESTAMP(6) NOT NULL,
    FOREIGN KEY (task_id) REFERENCES node_tasks(id)
);
