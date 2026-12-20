ALTER TABLE journey_runs ADD graph_snapshot JSON NULL,
    ADD matched_count INT NOT NULL DEFAULT 0, ADD skipped_count INT NOT NULL DEFAULT 0;
UPDATE journey_runs r JOIN journey_publications p ON p.publication_id=r.publication_id
SET r.graph_snapshot=p.graph_snapshot;
UPDATE journey_runs r SET matched_count=(
    SELECT COUNT(*) FROM run_segment_matches m WHERE m.run_id=r.id AND m.evaluation_no=r.evaluation_no
    AND m.outcome IN ('ENROLLED','ALREADY_ACTIVE')),
    skipped_count=(SELECT COUNT(*) FROM run_segment_matches m WHERE m.run_id=r.id
    AND m.evaluation_no=r.evaluation_no AND m.outcome='ALREADY_ACTIVE');
UPDATE journey_runs SET state='RETRY_PENDING' WHERE state='EVALUATING';
ALTER TABLE journey_runs MODIFY graph_snapshot JSON NOT NULL;

CREATE TABLE journey_node_profile_status (
    id CHAR(36) PRIMARY KEY,
    journey_run_id CHAR(36) NOT NULL,
    enrollment_id CHAR(36) NOT NULL,
    profile_id VARCHAR(128) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    step_no BIGINT NOT NULL,
    node_id CHAR(36) NOT NULL,
    node_type VARCHAR(32) NOT NULL,
    status VARCHAR(16) NOT NULL,
    due_at TIMESTAMP(6) NOT NULL,
    wait_started_at TIMESTAMP(6) NULL,
    claim_token CHAR(36),
    lease_until TIMESTAMP(6) NULL,
    failure_count INT NOT NULL DEFAULT 0,
    branch_key VARCHAR(36),
    next_node_id CHAR(36),
    reason_code VARCHAR(40),
    event_id CHAR(36),
    created_at TIMESTAMP(6) NOT NULL,
    processed_at TIMESTAMP(6) NULL,
    UNIQUE KEY uq_status_step (journey_run_id, profile_id, step_no),
    KEY ix_status_due (status, due_at, id),
    KEY ix_status_enrollment (enrollment_id, step_no),
    KEY ix_status_profile (profile_id, status),
    FOREIGN KEY (journey_run_id) REFERENCES journey_runs(id)
);

INSERT INTO journey_node_profile_status (
    id,journey_run_id,enrollment_id,profile_id,step_no,node_id,node_type,status,due_at,
    wait_started_at,failure_count,branch_key,next_node_id,reason_code,event_id,created_at,processed_at)
SELECT t.id,e.run_id,e.id,e.profile_id,t.step_no,t.node_id,t.node_type,
    CASE WHEN t.state='CANCELLED' THEN 'CANCELLED'
         WHEN n.outcome='FAILED' THEN 'FAILED'
         WHEN t.state='DONE' THEN 'SENT' ELSE 'NOT_SENT' END,
    t.due_at,t.wait_started_at,t.failure_count,n.branch_key,n.to_node_id,
    COALESCE(n.reason_code,CASE WHEN t.state='CANCELLED' THEN e.end_reason END),
    JSON_UNQUOTE(JSON_EXTRACT(n.evidence,'$.eventId')),e.started_at,
    COALESCE(n.decided_at,CASE WHEN t.state='CANCELLED' THEN e.ended_at END)
FROM node_tasks t JOIN enrollments e ON e.id=t.enrollment_id
LEFT JOIN node_transitions n ON n.task_id=t.id;

ALTER TABLE send_operations ADD attempts JSON NULL;
UPDATE send_operations o SET attempts=COALESCE((
    SELECT JSON_ARRAYAGG(JSON_OBJECT('id', a.id, 'attemptNo', a.attempt_no, 'state', a.state,
       'startedAt', DATE_FORMAT(TIMESTAMPADD(MICROSECOND, UNIX_TIMESTAMP(a.started_at)*1000000, TIMESTAMP('1970-01-01 00:00:00')),'%Y-%m-%dT%H:%i:%s.%fZ'),
       'finishedAt', DATE_FORMAT(TIMESTAMPADD(MICROSECOND, UNIX_TIMESTAMP(a.finished_at)*1000000, TIMESTAMP('1970-01-01 00:00:00')),'%Y-%m-%dT%H:%i:%s.%fZ'),
       'providerRequestId',a.provider_request_id,'resultCode',a.result_code))
    FROM send_attempts a WHERE a.operation_id=o.id),JSON_ARRAY());
ALTER TABLE send_operations MODIFY attempts JSON NOT NULL;

-- Tên FK mặc định từ các migration V9–V11, theo thứ tự khai báo.
ALTER TABLE send_operations DROP FOREIGN KEY send_operations_ibfk_1,
    ADD CONSTRAINT fk_send_profile_step FOREIGN KEY (task_id) REFERENCES journey_node_profile_status(id);
ALTER TABLE journey_events DROP FOREIGN KEY journey_events_ibfk_1;
ALTER TABLE journey_runs DROP FOREIGN KEY journey_runs_ibfk_2;
DROP TABLE send_attempts, connector_send_slots, node_transitions, node_tasks,
    active_enrollments, enrollments, run_segment_matches, journey_schedule_cursors, journey_publications;
ALTER TABLE journey_runs DROP COLUMN evaluation_no, DROP COLUMN retry_at;
UPDATE journeys SET status=CASE WHEN status='DRAFT' THEN 'DRAFT'
    WHEN execution_state='RUNNING' AND enrollment_state='OPEN' THEN 'ACTIVE' ELSE 'INACTIVE' END;
ALTER TABLE journeys DROP COLUMN enrollment_state, DROP COLUMN execution_state;
