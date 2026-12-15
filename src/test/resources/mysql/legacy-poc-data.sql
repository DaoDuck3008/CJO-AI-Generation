INSERT INTO campaigns (id, name)
VALUES ('20000000-0000-4000-8000-000000000001', 'Legacy smoke campaign');

INSERT INTO prompt_versions (id, version, content)
VALUES (100, 'legacy-smoke', 'Legacy smoke prompt');

INSERT INTO activations (
    id, campaign_id, prompt_version_id, user_request, status, generated_payload, created_at, updated_at
) VALUES
    ('20000000-0000-4000-8000-000000000002', '20000000-0000-4000-8000-000000000001',
     100, 'Previously confirmed', 'DRAFT',
     '{"usage":{"model":"legacy-model","promptTokens":30,"completionTokens":20,"totalTokens":50,"details":{"source":"fixture"}}}',
     '2025-01-01 00:00:00', '2025-01-01 00:00:00'),
    ('20000000-0000-4000-8000-000000000003', '20000000-0000-4000-8000-000000000001',
     100, 'Still a draft', 'DRAFT', '{}', '2025-01-01 00:00:00', '2025-01-01 00:00:00');

INSERT INTO activation_nodes (id, activation_id, category, type, name)
VALUES ('20000000-0000-4000-8000-000000000004', '20000000-0000-4000-8000-000000000002',
        'STARTER', 'SCHEDULED', 'Legacy start');
