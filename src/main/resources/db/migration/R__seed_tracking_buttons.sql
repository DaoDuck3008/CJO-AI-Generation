-- Chạy sau seed tài nguyên gửi. Thêm phiên bản 2 có nút theo dõi cho mẫu Email demo chưa được sửa,
-- giữ phiên bản 1 cho các Journey đã ghim.
INSERT INTO template_versions(template_id,version,channel,connector_id,content)
SELECT t.id,2,v.channel,v.connector_id,JSON_SET(v.content,'$.body',REPLACE(
    JSON_UNQUOTE(JSON_EXTRACT(v.content,'$.body')),'<p><strong>Xem lịch hẹn</strong></p>',
    CASE t.seed_key
        WHEN 'EMAIL-demo-maintenance' THEN '<p><a data-cjo-track style="display:inline-block;padding:12px 24px;border-radius:6px;background:#1d4ed8;color:#ffffff;text-decoration:none">Xác nhận lịch</a></p>'
        ELSE '<p><a data-cjo-track href="https://example.com/" style="display:inline-block;padding:12px 24px;border-radius:6px;background:#1d4ed8;color:#ffffff;text-decoration:none">Xem lịch</a></p>'
    END))
FROM message_templates t JOIN template_versions v ON v.template_id=t.id AND v.version=1
WHERE t.seed_key IN ('EMAIL-demo-maintenance','EMAIL-demo-consulting') AND t.current_version=1
  AND LOCATE('<p><strong>Xem lịch hẹn</strong></p>',JSON_UNQUOTE(JSON_EXTRACT(v.content,'$.body')))>0;

UPDATE message_templates t JOIN template_versions v ON v.template_id=t.id AND v.version=2
SET t.current_version=2
WHERE t.seed_key IN ('EMAIL-demo-maintenance','EMAIL-demo-consulting') AND t.current_version=1;
