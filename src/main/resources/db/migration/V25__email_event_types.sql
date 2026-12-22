-- Hai loại sự kiện Email cũ gộp thành CLICKED. MySQL chuẩn hóa JSON thành "khóa": "giá trị",
-- nên phép thay chuỗi chỉ chạm đúng thuộc tính eventType.
UPDATE journey_nodes SET configuration=JSON_SET(configuration,'$.eventType','CLICKED')
WHERE type='CHECK_INTERACTION'
  AND JSON_UNQUOTE(JSON_EXTRACT(configuration,'$.eventType')) IN ('EMAIL_CLICKED','BUSINESS_CONFIRMED');

UPDATE journey_runs SET graph_snapshot=CAST(REPLACE(REPLACE(CAST(graph_snapshot AS CHAR),
    '"eventType": "EMAIL_CLICKED"','"eventType": "CLICKED"'),
    '"eventType": "BUSINESS_CONFIRMED"','"eventType": "CLICKED"') AS JSON)
WHERE CAST(graph_snapshot AS CHAR) LIKE '%"eventType": "EMAIL\_CLICKED"%'
   OR CAST(graph_snapshot AS CHAR) LIKE '%"eventType": "BUSINESS\_CONFIRMED"%';

UPDATE agent_proposals SET proposal_payload=CAST(REPLACE(REPLACE(CAST(proposal_payload AS CHAR),
    '"eventType": "EMAIL_CLICKED"','"eventType": "CLICKED"'),
    '"eventType": "BUSINESS_CONFIRMED"','"eventType": "CLICKED"') AS JSON)
WHERE CAST(proposal_payload AS CHAR) LIKE '%"eventType": "EMAIL\_CLICKED"%'
   OR CAST(proposal_payload AS CHAR) LIKE '%"eventType": "BUSINESS\_CONFIRMED"%';

UPDATE journey_events SET event_type='CLICKED' WHERE event_type IN ('EMAIL_CLICKED','BUSINESS_CONFIRMED');
