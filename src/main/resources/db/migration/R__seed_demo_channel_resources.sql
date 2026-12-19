INSERT INTO channel_connectors(channel,code,seed_key,name,provider,secret_ref,demo)
VALUES ('EMAIL','demo-email','demo-email','Kết nối EMAIL mẫu','RESEND',NULL,TRUE)
ON DUPLICATE KEY UPDATE id=id;

INSERT INTO message_templates(channel,code,seed_key,current_version)
VALUES ('EMAIL','demo-maintenance','EMAIL-demo-maintenance',1) ON DUPLICATE KEY UPDATE id=id;

INSERT INTO template_versions(template_id,version,channel,connector_id,content)
SELECT t.id,1,t.channel,c.id,JSON_OBJECT(
    'name','Nhắc lịch bảo dưỡng', 'connectorId',c.id, 'providerTemplateCode','demo-maintenance',
    'unit','Trung tâm chăm sóc khách hàng', 'title','Nhắc lịch bảo dưỡng',
    'body','<h2>Nhắc lịch bảo dưỡng</h2><p>Xin chào {{ho_ten}}. Xe của bạn có lịch bảo dưỡng ngày {{ngay_bao_duong}}. Vui lòng xem lại lịch và chuẩn bị thông tin cần thiết.</p><p><strong>Xem lịch hẹn</strong></p>',
    'button','Xem lịch hẹn', 'variables',JSON_ARRAY(
        JSON_OBJECT('name','ho_ten','type','TEXT','required',CAST('true' AS JSON),'fieldId',n.id),
        JSON_OBJECT('name','ngay_bao_duong','type','DATE','required',CAST('true' AS JSON),'fieldId',d.id)))
FROM message_templates t
JOIN channel_connectors c ON c.channel=t.channel AND c.seed_key='demo-email'
JOIN cdp_fields n ON n.code='full_name'
JOIN cdp_fields d ON d.code='maintenance_date'
WHERE t.seed_key='EMAIL-demo-maintenance'
ON DUPLICATE KEY UPDATE version=template_versions.version;

INSERT INTO message_templates(channel,code,seed_key,current_version)
VALUES ('EMAIL','demo-consulting','EMAIL-demo-consulting',1) ON DUPLICATE KEY UPDATE id=id;

INSERT INTO template_versions(template_id,version,channel,connector_id,content)
SELECT t.id,1,t.channel,c.id,JSON_OBJECT(
    'name','Nhắc lịch tư vấn', 'connectorId',c.id, 'providerTemplateCode','demo-consulting',
    'unit','Trung tâm chăm sóc khách hàng', 'title','Nhắc lịch tư vấn',
    'body','<h2>Nhắc lịch tư vấn</h2><p>Xin chào {{ho_ten}}. Lịch tư vấn của bạn được đặt vào {{lich_tu_van}}. Vui lòng xem lại lịch và chuẩn bị thông tin cần thiết.</p><p><strong>Xem lịch hẹn</strong></p>',
    'button','Xem lịch hẹn', 'variables',JSON_ARRAY(
        JSON_OBJECT('name','ho_ten','type','TEXT','required',CAST('true' AS JSON),'fieldId',n.id),
        JSON_OBJECT('name','lich_tu_van','type','DATETIME','required',CAST('true' AS JSON),'fieldId',d.id)))
FROM message_templates t
JOIN channel_connectors c ON c.channel=t.channel AND c.seed_key='demo-email'
JOIN cdp_fields n ON n.code='full_name'
JOIN cdp_fields d ON d.code='appointment_at'
WHERE t.seed_key='EMAIL-demo-consulting'
ON DUPLICATE KEY UPDATE version=template_versions.version;

INSERT INTO channel_connectors(channel,code,seed_key,name,provider,secret_ref,demo)
VALUES ('ZNS','demo-zns','demo-zns','Kết nối ZNS mẫu','ZALO',NULL,TRUE)
ON DUPLICATE KEY UPDATE id=id;

INSERT INTO message_templates(channel,code,seed_key,current_version)
VALUES ('ZNS','demo-maintenance','ZNS-demo-maintenance',1) ON DUPLICATE KEY UPDATE id=id;

INSERT INTO template_versions(template_id,version,channel,connector_id,content)
SELECT t.id,1,t.channel,c.id,JSON_OBJECT(
    'name','Nhắc lịch bảo dưỡng', 'connectorId',c.id, 'providerTemplateCode','demo-maintenance',
    'unit','Trung tâm chăm sóc khách hàng', 'title','Nhắc lịch bảo dưỡng',
    'body','Xin chào {{ho_ten}}. Xe của bạn có lịch bảo dưỡng ngày {{ngay_bao_duong}}. Vui lòng xem lại lịch và chuẩn bị thông tin cần thiết.',
    'button','Xem lịch hẹn', 'variables',JSON_ARRAY(
        JSON_OBJECT('name','ho_ten','type','TEXT','required',CAST('true' AS JSON),'fieldId',n.id),
        JSON_OBJECT('name','ngay_bao_duong','type','DATE','required',CAST('true' AS JSON),'fieldId',d.id)))
FROM message_templates t
JOIN channel_connectors c ON c.channel=t.channel AND c.seed_key='demo-zns'
JOIN cdp_fields n ON n.code='full_name'
JOIN cdp_fields d ON d.code='maintenance_date'
WHERE t.seed_key='ZNS-demo-maintenance'
ON DUPLICATE KEY UPDATE version=template_versions.version;

INSERT INTO message_templates(channel,code,seed_key,current_version)
VALUES ('ZNS','demo-consulting','ZNS-demo-consulting',1) ON DUPLICATE KEY UPDATE id=id;

INSERT INTO template_versions(template_id,version,channel,connector_id,content)
SELECT t.id,1,t.channel,c.id,JSON_OBJECT(
    'name','Nhắc lịch tư vấn', 'connectorId',c.id, 'providerTemplateCode','demo-consulting',
    'unit','Trung tâm chăm sóc khách hàng', 'title','Nhắc lịch tư vấn',
    'body','Xin chào {{ho_ten}}. Lịch tư vấn của bạn được đặt vào {{lich_tu_van}}. Vui lòng xem lại lịch và chuẩn bị thông tin cần thiết.',
    'button','Xem lịch hẹn', 'variables',JSON_ARRAY(
        JSON_OBJECT('name','ho_ten','type','TEXT','required',CAST('true' AS JSON),'fieldId',n.id),
        JSON_OBJECT('name','lich_tu_van','type','DATETIME','required',CAST('true' AS JSON),'fieldId',d.id)))
FROM message_templates t
JOIN channel_connectors c ON c.channel=t.channel AND c.seed_key='demo-zns'
JOIN cdp_fields n ON n.code='full_name'
JOIN cdp_fields d ON d.code='appointment_at'
WHERE t.seed_key='ZNS-demo-consulting'
ON DUPLICATE KEY UPDATE version=template_versions.version;
