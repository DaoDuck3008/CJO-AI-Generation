CREATE TABLE journey_publications (
    publication_id CHAR(36) PRIMARY KEY,
    journey_id CHAR(36) NOT NULL,
    published_at TIMESTAMP(6) NOT NULL,
    graph_snapshot JSON NOT NULL,
    FOREIGN KEY (journey_id) REFERENCES journeys(id)
);

CREATE TABLE journey_schedule_cursors (
    journey_id CHAR(36) PRIMARY KEY,
    publication_id CHAR(36) NOT NULL,
    next_due_at TIMESTAMP(6) NULL,
    KEY ix_cursor_due (next_due_at, journey_id),
    FOREIGN KEY (journey_id) REFERENCES journeys(id),
    FOREIGN KEY (publication_id) REFERENCES journey_publications(publication_id)
);

CREATE TABLE journey_runs (
    id CHAR(36) PRIMARY KEY,
    journey_id CHAR(36) NOT NULL,
    publication_id CHAR(36) NOT NULL,
    scheduled_at TIMESTAMP(6) NOT NULL,
    state VARCHAR(24) NOT NULL,
    evaluation_no BIGINT NOT NULL DEFAULT 0,
    retry_at TIMESTAMP(6) NULL,
    closed_reason VARCHAR(40),
    finalized_at TIMESTAMP(6) NULL,
    UNIQUE KEY uq_run_time (journey_id, scheduled_at),
    KEY ix_run_retry (state, retry_at, id),
    FOREIGN KEY (journey_id) REFERENCES journeys(id),
    FOREIGN KEY (publication_id) REFERENCES journey_publications(publication_id)
);

CREATE TABLE run_segment_matches (
    run_id CHAR(36) NOT NULL,
    evaluation_no BIGINT NOT NULL,
    profile_id VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    outcome VARCHAR(24) NOT NULL DEFAULT 'STAGED',
    PRIMARY KEY (run_id, evaluation_no, profile_id),
    FOREIGN KEY (run_id) REFERENCES journey_runs(id)
);

CREATE TABLE enrollments (
    id CHAR(36) PRIMARY KEY,
    run_id CHAR(36) NOT NULL,
    profile_id VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    state VARCHAR(24) NOT NULL,
    current_step_no BIGINT NOT NULL,
    started_at TIMESTAMP(6) NOT NULL,
    ended_at TIMESTAMP(6) NULL,
    end_reason VARCHAR(40),
    UNIQUE KEY uq_enrollment_profile (run_id, profile_id),
    FOREIGN KEY (run_id) REFERENCES journey_runs(id)
);

CREATE TABLE active_enrollments (
    journey_id CHAR(36) NOT NULL,
    profile_id VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    enrollment_id CHAR(36) NOT NULL UNIQUE,
    PRIMARY KEY (journey_id, profile_id),
    FOREIGN KEY (journey_id) REFERENCES journeys(id),
    FOREIGN KEY (enrollment_id) REFERENCES enrollments(id)
);
