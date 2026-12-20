ALTER TABLE journey_runs ADD started_at TIMESTAMP(6) NULL;
UPDATE journey_runs SET started_at=COALESCE(finalized_at,scheduled_at);

CREATE TABLE journey_manual_executions (
    id CHAR(36) PRIMARY KEY,
    journey_id CHAR(36) NOT NULL,
    publication_id CHAR(36) NOT NULL,
    journey_run_id CHAR(36),
    action VARCHAR(16) NOT NULL,
    scheduled_at TIMESTAMP(6) NOT NULL,
    state VARCHAR(16) NOT NULL,
    requested_at TIMESTAMP(6) NOT NULL,
    started_at TIMESTAMP(6) NULL,
    finished_at TIMESTAMP(6) NULL,
    error_code VARCHAR(40),
    request_id VARCHAR(64) NOT NULL,
    KEY ix_manual_queue (state, requested_at, id),
    KEY ix_manual_journey (journey_id, requested_at, id),
    FOREIGN KEY (journey_id) REFERENCES journeys(id),
    FOREIGN KEY (journey_run_id) REFERENCES journey_runs(id)
);
