CREATE TABLE audit_log (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    journey_id CHAR(36) NOT NULL,
    action VARCHAR(40) NOT NULL,
    draft_revision BIGINT,
    publication_id CHAR(36),
    request_id VARCHAR(64) NOT NULL,
    occurred_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    KEY ix_audit_journey_time (journey_id, occurred_at, id),
    CONSTRAINT fk_audit_journey FOREIGN KEY (journey_id) REFERENCES journeys (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
