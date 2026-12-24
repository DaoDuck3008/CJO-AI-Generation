package com.example.cjoagent.layer.application.support;

import java.util.ArrayList;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.example.cjoagent.layer.application.service.ProfileService;

import lombok.RequiredArgsConstructor;

/**
 * Tìm nơi đang tham chiếu một tài nguyên trước khi xóa. Quét bản nháp, bản phát hành và ảnh chụp của
 * kỳ chạy, vì runtime vẫn đọc tài nguyên theo ID.
 */
@Component
@RequiredArgsConstructor
public class ResourceUsage {
    private final JdbcTemplate jdbc;

    public List<String> segment(long id) {
        var usages = new ArrayList<String>();
        usages.addAll(journeys("segmentIds[*]", id));
        return usages;
    }

    public List<String> template(long id) {
        var usages = new ArrayList<String>(journeys("templateId", id));
        usages.addAll(sent("template_id", id));
        return usages;
    }

    public List<String> connector(long id) {
        var usages = new ArrayList<String>(journeys("connectorId", id));
        usages.addAll(
                jdbc.queryForList(
                        "SELECT DISTINCT CONCAT('Mẫu gửi ', t.code) FROM template_versions v JOIN"
                                + " message_templates t ON t.id=v.template_id WHERE"
                                + " v.connector_id=?",
                        String.class,
                        id));
        usages.addAll(sent("connector_id", id));
        return usages;
    }

    public List<String> field(long id) {
        var usages = new ArrayList<String>(journeys("fieldId", id));
        usages.addAll(
                jdbc.queryForList(
                        "SELECT CONCAT('Segment ', name) FROM segments WHERE "
                                + contains("expression", "fieldId"),
                        String.class,
                        id));
        usages.addAll(
                jdbc.queryForList(
                        "SELECT DISTINCT CONCAT('Mẫu gửi ', t.code) FROM template_versions v JOIN"
                                + " message_templates t ON t.id=v.template_id WHERE "
                                + contains("v.content", "fieldId"),
                        String.class,
                        id));
        return usages;
    }

    private List<String> journeys(String key, long id) {
        return jdbc.queryForList(
                "SELECT CONCAT('Journey ', j.name) FROM journeys j WHERE "
                        + contains("j.draft_metadata", key)
                        + " OR "
                        + contains("j.published_metadata", key)
                        + " OR EXISTS (SELECT 1 FROM journey_nodes n WHERE n.journey_id=j.id AND "
                        + contains("n.configuration", key)
                        + ") OR EXISTS (SELECT 1 FROM journey_runs r WHERE r.journey_id=j.id AND "
                        + contains("r.graph_snapshot", key)
                        + ")",
                String.class,
                id,
                id,
                id,
                id);
    }

    private List<String> sent(String column, long id) {
        Integer count =
                jdbc.queryForObject(
                        "SELECT COUNT(*) FROM send_operations WHERE " + column + "=?",
                        Integer.class,
                        id);
        return count == null || count == 0 ? List.of() : List.of("Lịch sử gửi");
    }

    /** Khớp giá trị số của khóa ở mọi độ sâu trong cột JSON. */
    private static String contains(String column, String key) {
        return "JSON_CONTAINS(COALESCE(JSON_EXTRACT("
                + column
                + ", '$**."
                + key
                + "'), JSON_ARRAY()), CAST(? AS JSON))";
    }

    /** Chặn thao tác xóa và nêu tối đa năm nơi đang dùng. */
    public static void requireUnused(List<String> usages) {
        if (!usages.isEmpty()) {
            throw new ProfileService.Conflict(
                    "Đang được dùng bởi: "
                            + String.join(", ", usages.stream().limit(5).toList())
                            + ".");
        }
    }
}
