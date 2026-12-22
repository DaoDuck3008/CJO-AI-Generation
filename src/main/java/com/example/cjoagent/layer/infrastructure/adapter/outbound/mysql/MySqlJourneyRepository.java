package com.example.cjoagent.layer.infrastructure.adapter.outbound.mysql;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.example.cjoagent.layer.application.port.outbound.JourneyRepositoryPort;
import com.example.cjoagent.layer.domain.model.Journey;
import com.example.cjoagent.layer.domain.model.PageQuery;
import com.example.cjoagent.layer.domain.model.PageResult;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class MySqlJourneyRepository implements JourneyRepositoryPort {
    private static final String SELECT =
            """
            SELECT id, campaign_id, name, status, draft_revision,
                   draft_metadata IS NOT NULL AS has_draft,
                   (published_metadata IS NOT NULL AND publication_id IS NOT NULL) AS has_published,
                   created_at, updated_at, published_at
            FROM journeys
            """;
    private static final String HAS_PUBLICATION =
            "(published_metadata IS NOT NULL AND publication_id IS NOT NULL)";

    private final JdbcTemplate jdbc;
    private final Clock clock;

    /** Tìm Journey trên toàn bộ Campaign theo tên và phân trang sau khi lọc. */
    @Override
    public PageResult<Journey> search(PageQuery page) {
        String where = " WHERE LOCATE(?, name) > 0";
        long total =
                jdbc.queryForObject(
                        "SELECT COUNT(*) FROM journeys" + where, Long.class, page.text());
        var items =
                jdbc.query(
                        SELECT
                                + where
                                + " ORDER BY updated_at "
                                + page.direction().name()
                                + ", id ASC LIMIT ? OFFSET ?",
                        (row, index) -> read(row),
                        page.text(),
                        page.pageSize(),
                        page.offset());
        return new PageResult<>(items, page.page(), page.pageSize(), total);
    }

    /** Lọc cả tập Journey theo Campaign rồi mới áp dụng phân trang. */
    @Override
    public PageResult<Journey> listByCampaign(
            UUID campaignId, PageQuery page, Sort sort, PublicationFilter filter) {
        String where =
                " WHERE campaign_id = ? AND LOCATE(?, name) > 0"
                        + switch (filter) {
                            case ALL -> "";
                            case DRAFT -> " AND NOT " + HAS_PUBLICATION;
                            case PUBLISHED -> " AND " + HAS_PUBLICATION;
                        };
        String column =
                switch (sort) {
                    case NAME -> "name";
                    case UPDATED_AT -> "updated_at";
                };
        String direction = page.direction().name();
        String argsId = campaignId.toString();
        long total =
                jdbc.queryForObject(
                        "SELECT COUNT(*) FROM journeys" + where, Long.class, argsId, page.text());
        List<Journey> items =
                jdbc.query(
                        SELECT
                                + where
                                + " ORDER BY "
                                + column
                                + " "
                                + direction
                                + ", id ASC LIMIT ? OFFSET ?",
                        (row, index) -> read(row),
                        argsId,
                        page.text(),
                        page.pageSize(),
                        page.offset());
        return new PageResult<>(items, page.page(), page.pageSize(), total);
    }

    /** Đọc metadata và revision của Journey. */
    @Override
    public Optional<Journey> find(UUID id) {
        return jdbc
                .query(SELECT + " WHERE id = ?", (row, index) -> read(row), id.toString())
                .stream()
                .findFirst();
    }

    /** Khóa Journey trước mọi thay đổi graph, revision hoặc dấu phát hành. */
    @Override
    public Optional<Journey> lock(UUID id) {
        return jdbc
                .query(
                        SELECT + " WHERE id = ? FOR UPDATE",
                        (row, index) -> read(row),
                        id.toString())
                .stream()
                .findFirst();
    }

    /** Tạo metadata Journey trước khi lưu graph trong cùng giao dịch. */
    @Override
    public void insert(UUID id, UUID campaignId, String name) {
        var now = Timestamp.from(clock.instant());
        jdbc.update(
                "INSERT INTO journeys (id, campaign_id, name, created_at, updated_at) VALUES (?, ?,"
                        + " ?, ?, ?)",
                id.toString(),
                campaignId.toString(),
                name,
                now,
                now);
    }

    /** Tăng revision trên cùng Journey để dấu sửa không bị dùng lại khi mở bản nháp mới. */
    @Override
    public Journey advanceDraftRevision(UUID id) {
        jdbc.update(
                "UPDATE journeys SET draft_revision = draft_revision + 1, updated_at = ? WHERE id ="
                        + " ?",
                Timestamp.from(clock.instant()),
                id.toString());
        return find(id).orElseThrow();
    }

    /** Ghi audit bằng kết nối của giao dịch đang sửa bản nháp. */
    @Override
    public void appendDraftAudit(UUID id, long revision, AuditAction action, String requestId) {
        jdbc.update(
                "INSERT INTO audit_log (journey_id, action, draft_revision, request_id,"
                        + " occurred_at) VALUES (?, ?, ?, ?, ?)",
                id.toString(),
                action.name(),
                revision,
                requestId,
                Timestamp.from(clock.instant()));
    }

    private Journey read(ResultSet row) throws SQLException {
        var publishedAt = row.getTimestamp("published_at");
        return new Journey(
                UUID.fromString(row.getString("id")),
                UUID.fromString(row.getString("campaign_id")),
                row.getString("name"),
                row.getString("status"),
                row.getBoolean("has_draft"),
                row.getBoolean("has_published"),
                row.getLong("draft_revision"),
                row.getTimestamp("created_at").toInstant(),
                row.getTimestamp("updated_at").toInstant(),
                publishedAt == null ? null : publishedAt.toInstant());
    }
}
