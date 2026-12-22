package db.migration;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import lombok.extern.slf4j.Slf4j;

/**
 * Chỉnh các mốc từng do MySQL tự ghi về cùng cách biểu diễn với mốc do ứng dụng ghi. Độ lệch được đo
 * trên chính kết nối đang dùng, bằng 0 khi MySQL và ứng dụng cùng múi giờ. Mốc lịch và tiến độ chạy
 * do ứng dụng ghi được giữ nguyên.
 */
@Slf4j
public class V19__align_database_times extends BaseJavaMigration {
    private static final Map<String, List<String>> COLUMNS =
            Map.of(
                    "agent_conversations", List.of("created_at", "updated_at"),
                    "agent_messages", List.of("created_at"),
                    "agent_proposals", List.of("created_at", "applied_at"),
                    "agent_turns", List.of("created_at", "updated_at", "lease_until"),
                    "audit_log", List.of("occurred_at"),
                    "journeys", List.of("created_at", "updated_at", "published_at"),
                    "profile_imports", List.of("created_at", "confirmed_at", "retry_at"));

    @Override
    public void migrate(Context context) {
        var jdbc = new JdbcTemplate(new SingleConnectionDataSource(context.getConnection(), true));
        var database = jdbc.queryForObject("SELECT CURRENT_TIMESTAMP(6)", Timestamp.class);
        long skew = Duration.between(database.toInstant(), Instant.now()).toSeconds();
        // Múi giờ lệch nhau theo bội số 15 phút, phần lẻ là sai số đồng hồ.
        long shift = Math.round(skew / 900.0) * 900;
        log.info("Chỉnh mốc thời gian do MySQL ghi, độ lệch {} giây", shift);
        if (shift == 0) {
            return;
        }
        COLUMNS.forEach(
                (table, columns) ->
                        jdbc.update(
                                "UPDATE "
                                        + table
                                        + " SET "
                                        + columns.stream()
                                                .map(
                                                        column ->
                                                                column
                                                                        + " = TIMESTAMPADD(SECOND, "
                                                                        + shift
                                                                        + ", "
                                                                        + column
                                                                        + ")")
                                                .collect(Collectors.joining(", "))));
    }
}
