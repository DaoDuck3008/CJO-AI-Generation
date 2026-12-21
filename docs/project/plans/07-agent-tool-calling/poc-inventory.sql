-- Chạy trên bản sao MySQL trước khi chuyển PoC.
SELECT a.status, COUNT(*) AS activation_count,
       SUM(a.generated_payload IS NOT NULL) AS with_payload,
       SUM(COALESCE(n.node_count, 0)) AS total_nodes
FROM activations a
LEFT JOIN (
    SELECT activation_id, COUNT(*) AS node_count
    FROM activation_nodes
    GROUP BY activation_id
) n ON n.activation_id = a.id
GROUP BY a.status
ORDER BY a.status;

SELECT a.id, a.campaign_id, a.prompt_version_id, a.status,
       JSON_TYPE(a.generated_payload) AS payload_type,
       JSON_UNQUOTE(JSON_EXTRACT(a.generated_payload, '$.modelStatus')) AS model_status,
       JSON_LENGTH(a.generated_payload, '$.segmentIds') AS segment_count,
       JSON_LENGTH(a.generated_payload, '$.nodeRequests') AS payload_node_count,
       COALESCE(n.node_count, 0) AS persisted_node_count,
       c.id IS NULL AS missing_campaign,
       p.id IS NULL AS missing_prompt
FROM activations a
LEFT JOIN campaigns c ON c.id = a.campaign_id
LEFT JOIN prompt_versions p ON p.id = a.prompt_version_id
LEFT JOIN (
    SELECT activation_id, COUNT(*) AS node_count
    FROM activation_nodes
    GROUP BY activation_id
) n ON n.activation_id = a.id
ORDER BY a.id;
