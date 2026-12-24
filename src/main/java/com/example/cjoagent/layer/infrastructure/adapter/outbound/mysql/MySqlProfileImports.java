package com.example.cjoagent.layer.infrastructure.adapter.outbound.mysql;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

import javax.sql.DataSource;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.example.cjoagent.layer.application.port.outbound.OriginalCsvStoragePort;
import com.example.cjoagent.layer.application.port.outbound.ProfileImportRepositoryPort;
import com.example.cjoagent.layer.domain.model.CdpField;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

@Repository
public class MySqlProfileImports implements ProfileImportRepositoryPort {
    private static final String BATCH_SELECT =
            """
            SELECT profile_imports.*,
              (SELECT COUNT(*) FROM profile_import_rows r
                WHERE r.import_id = profile_imports.id) total_rows,
              (SELECT COUNT(*) FROM profile_import_rows r
                WHERE r.import_id = profile_imports.id AND r.status = 'SUCCEEDED') succeeded_rows,
              (SELECT COUNT(*) FROM profile_import_rows r
                WHERE r.import_id = profile_imports.id AND r.status = 'INVALID') invalid_rows
            FROM profile_imports
            """;
    private final JdbcTemplate jdbc;
    private final DataSource dataSource;
    private final ObjectMapper mapper;
    private final Clock clock;

    public MySqlProfileImports(
            JdbcTemplate jdbc, DataSource dataSource, ObjectMapper mapper, Clock clock) {
        this.jdbc = jdbc;
        this.dataSource = dataSource;
        this.mapper = mapper;
        this.clock = clock;
    }

    /** Đọc CDPField từ MySQL. Có thể đọc cả trường đã ngừng dùng để duy trì mapping ES. */
    @Override
    public List<CdpField> fields(boolean activeOnly) {
        return jdbc.query(
                "SELECT * FROM cdp_fields "
                        + (activeOnly ? "WHERE active = TRUE " : "")
                        + "ORDER BY id",
                (rs, i) -> field(rs));
    }

    /** Tạo định nghĩa thuộc tính và trả ID số được cấp bởi MySQL. */
    @Override
    public CdpField addField(String code, String label, CdpField.Type type, boolean required) {
        try {
            jdbc.update(
                    "INSERT INTO cdp_fields (code, label, field_type, required) VALUES (?, ?, ?,"
                            + " ?)",
                    code,
                    label,
                    type.name(),
                    required);
        } catch (DuplicateKeyException ex) {
            throw new DuplicateField();
        }
        return jdbc.queryForObject(
                "SELECT * FROM cdp_fields WHERE code = ?", (rs, i) -> field(rs), code);
    }

    @Override
    public void updateField(long id, String label, boolean required) {
        jdbc.update(
                "UPDATE cdp_fields SET label = ?, required = ? WHERE id = ?", label, required, id);
    }

    /** Giữ dòng định nghĩa để mapping ES và dữ liệu cũ vẫn đọc được. */
    @Override
    public void deactivateField(long id) {
        jdbc.update("UPDATE cdp_fields SET active = FALSE, required = FALSE WHERE id = ?", id);
    }

    /** Đọc một đợt nhập cùng metadata của tệp, ánh xạ và trạng thái hiện tại. */
    @Override
    public Batch batch(UUID id) {
        return jdbc.query(BATCH_SELECT + " WHERE id = ?", this::mapBatch, id.toString()).stream()
                .findFirst()
                .orElseThrow(Missing::new);
    }

    /** Đọc một trang đợt nhập, mới nhất trước. */
    @Override
    public List<Batch> recent(int offset, int limit) {
        return jdbc.query(
                BATCH_SELECT + " ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?",
                this::mapBatch,
                limit,
                offset);
    }

    @Override
    public int count() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM profile_imports", Integer.class);
    }

    /** Đọc các dòng sau số dòng của cursor để giữ thứ tự trong CSV gốc. */
    @Override
    public List<Row> rows(UUID id, int after, int limit, String status) {
        return jdbc.query(
                """
                SELECT * FROM profile_import_rows
                WHERE import_id = ? AND line_no > ? AND (? IS NULL OR status = ?)
                ORDER BY line_no LIMIT ?
                """,
                this::row,
                id.toString(),
                after,
                status,
                status,
                limit);
    }

    /** Lưu đợt xem trước và toàn bộ trạng thái dòng trong cùng giao dịch. */
    @Override
    @Transactional
    public void save(Batch batch, List<Row> rows) {
        var objectKey =
                batch.source().equals("CSV") ? OriginalCsvStoragePort.objectKey(batch.id()) : null;
        jdbc.update(
                """
                INSERT INTO profile_imports
                (id, source, seed_version, object_key, checksum, column_mapping, ignored_columns, schema_key, status, created_at, file_name)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PREVIEW', ?, ?)
                """,
                batch.id().toString(),
                batch.source(),
                batch.seedVersion(),
                objectKey,
                batch.checksum(),
                json(batch.columns()),
                json(batch.ignoredColumns()),
                batch.schemaKey(),
                Timestamp.from(clock.instant()),
                batch.fileName());
        jdbc.batchUpdate(
                """
                INSERT INTO profile_import_rows (import_id, line_no, external_id, profile_id, status, error_message)
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                rows,
                500,
                (ps, row) -> {
                    ps.setString(1, batch.id().toString());
                    ps.setInt(2, row.number());
                    ps.setString(3, row.externalId());
                    ps.setString(4, row.profileId());
                    ps.setString(5, row.status());
                    ps.setString(6, row.error());
                });
    }

    /**
     * Giữ advisory lock theo tên cơ sở dữ liệu và dùng đúng kết nối MySQL đã nhận khóa.
     * Thao tác không chờ nếu tiến trình khác đang giữ khóa. Giải phóng khóa trước khi trả kết nối.
     */
    @Override
    public <T> Optional<T> locked(Function<Work, T> work) {
        try (var connection = dataSource.getConnection()) {
            var session = new JdbcTemplate(new SingleConnectionDataSource(connection, true));
            var key =
                    session.queryForObject(
                            "SELECT CONCAT('cjo:profiles:', LEFT(SHA2(DATABASE(), 256), 48))",
                            String.class);
            if (!Boolean.TRUE.equals(
                    session.queryForObject("SELECT GET_LOCK(?, 0)", Boolean.class, key))) {
                return Optional.empty();
            }
            try {
                return Optional.of(work.apply(new Session(session, key)));
            } finally {
                try {
                    session.queryForObject("SELECT RELEASE_LOCK(?)", Integer.class, key);
                } catch (RuntimeException ex) {
                    // Ensure a pooled connection with unknown lock state cannot be reused.
                    connection.abort(Runnable::run);
                    throw ex;
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Không lấy được kết nối xử lý hồ sơ.", ex);
        }
    }

    private class Session implements Work {
        private final JdbcTemplate session;
        private final String key;

        Session(JdbcTemplate session, String key) {
            this.session = session;
            this.key = key;
        }

        /** Đối chiếu chủ khóa với connection ID hiện tại trước khi tiếp tục ghi ES. */
        public boolean ownsLock() {
            return Boolean.TRUE.equals(
                    session.queryForObject(
                            "SELECT IS_USED_LOCK(?) = CONNECTION_ID()", Boolean.class, key));
        }

        /** Tìm đợt nhập cũ theo phiên bản fixture để gọi lại seed an toàn. */
        public Optional<Batch> seed(String version) {
            return session
                    .query(
                            BATCH_SELECT + " WHERE seed_version = ?",
                            MySqlProfileImports.this::mapBatch,
                            version)
                    .stream()
                    .findFirst();
        }

        /** Chọn đợt QUEUED theo thứ tự xác nhận để đợt cũ được xử lý trước. */
        public Optional<Batch> oldestConfirmed() {
            return session
                    .query(
                            BATCH_SELECT
                                    + " WHERE status = 'QUEUED' ORDER BY confirmed_at, id LIMIT 1",
                            MySqlProfileImports.this::mapBatch)
                    .stream()
                    .findFirst();
        }

        /** Chỉ chuyển đợt PREVIEW sang QUEUED và ghi mốc xác nhận. */
        public void confirm(UUID id) {
            session.update(
                    """
                    UPDATE profile_imports SET status = 'QUEUED', confirmed_at = ?
                    WHERE id = ? AND status = 'PREVIEW'
                    """,
                    Timestamp.from(clock.instant()),
                    id.toString());
        }

        /** Lấy cả dòng PENDING và WRITING để tiếp tục sau khi tiến trình dừng giữa chừng. */
        public List<Row> pending(UUID id, int limit) {
            return session.query(
                    """
                    SELECT * FROM profile_import_rows WHERE import_id = ? AND status IN ('PENDING', 'WRITING')
                    ORDER BY line_no LIMIT ?
                    """,
                    MySqlProfileImports.this::row,
                    id.toString(),
                    limit);
        }

        /** Ghi trạng thái và lỗi của đúng dòng trong đợt nhập. */
        public void update(Row row, String status, String message) {
            session.update(
                    """
                    UPDATE profile_import_rows SET status = ?, error_message = ? WHERE import_id = ? AND line_no = ?
                    """,
                    status,
                    message,
                    row.importId().toString(),
                    row.number());
        }

        /** Đặt mốc thử lại và giữ thông báo lỗi cho đợt đang chờ xử lý. */
        public void waitToRetry(UUID id, String message) {
            session.update(
                    """
                    UPDATE profile_imports SET retry_at = ?, last_error = ?
                    WHERE id = ?
                    """,
                    Timestamp.from(clock.instant().plusSeconds(5)),
                    message,
                    id.toString());
        }

        /** Đánh dấu đợt đã xử lý hết, xóa mốc thử lại và lỗi tạm thời. */
        public void finish(UUID id) {
            session.update(
                    "UPDATE profile_imports SET status = 'COMPLETED', last_error = NULL, retry_at ="
                            + " NULL WHERE id = ?",
                    id.toString());
        }
    }

    private CdpField field(ResultSet rs) throws SQLException {
        return new CdpField(
                rs.getLong("id"),
                rs.getString("code"),
                rs.getString("label"),
                CdpField.Type.valueOf(rs.getString("field_type")),
                rs.getBoolean("required"));
    }

    private Batch mapBatch(ResultSet rs, int index) throws SQLException {
        var retryAt = rs.getTimestamp("retry_at");
        return new Batch(
                UUID.fromString(rs.getString("id")),
                rs.getString("source"),
                rs.getString("seed_version"),
                rs.getString("checksum"),
                read(rs.getString("column_mapping"), new TypeReference<>() {}),
                read(rs.getString("ignored_columns"), new TypeReference<>() {}),
                rs.getString("schema_key"),
                rs.getString("status"),
                rs.getString("last_error"),
                retryAt == null || !retryAt.toInstant().isAfter(clock.instant()),
                rs.getTimestamp("created_at").toInstant(),
                rs.getString("file_name"),
                rs.getInt("total_rows"),
                rs.getInt("succeeded_rows"),
                rs.getInt("invalid_rows"));
    }

    private Row row(ResultSet rs, int index) throws SQLException {
        return new Row(
                UUID.fromString(rs.getString("import_id")),
                rs.getInt("line_no"),
                rs.getString("external_id"),
                rs.getString("profile_id"),
                rs.getString("status"),
                rs.getString("error_message"));
    }

    private String json(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private <T> T read(String value, TypeReference<T> type) {
        try {
            return mapper.readValue(value, type);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
