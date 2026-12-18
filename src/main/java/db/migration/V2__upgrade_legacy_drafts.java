package db.migration;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public class V2__upgrade_legacy_drafts extends BaseJavaMigration {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Map<String, String> USAGE_COLUMNS =
            Map.of(
                    "generation_model", "VARCHAR(128)",
                    "prompt_tokens", "INT",
                    "completion_tokens", "INT",
                    "total_tokens", "INT",
                    "generation_usage", "JSON");

    @Override
    public void migrate(Context context) throws SQLException {
        var connection = context.getConnection();
        var jdbc = new JdbcTemplate(new SingleConnectionDataSource(connection, true));
        String database = connection.getCatalog();
        var added = ensureColumns(jdbc, "activations", USAGE_COLUMNS);
        var znsColumns =
                ensureColumns(jdbc, "activation_nodes", Map.of("zns_template_id", "VARCHAR(128)"));
        if (!znsColumns.isEmpty()) {
            log.info(
                    "CJO node migration completed: database={}, columnsAdded={}",
                    database,
                    znsColumns);
        }
        int confirmed =
                jdbc.update(
                        """
                        UPDATE activations SET status = 'CONFIRMED', updated_at = updated_at
                        WHERE status = 'DRAFT' AND generated_payload IS NOT NULL
                          AND EXISTS (SELECT 1 FROM activation_nodes WHERE activation_id = activations.id)
                        """);
        if (confirmed > 0) {
            log.info(
                    "CJO confirmation state migrated: database={}, activationsConfirmed={}",
                    database,
                    confirmed);
        }

        var legacyDrafts =
                jdbc.query(
                        """
                        SELECT id, generated_payload FROM activations
                        WHERE generation_model IS NULL AND generated_payload LIKE ?
                        """,
                        (row, index) ->
                                new LegacyDraft(
                                        row.getString("id"), row.getString("generated_payload")),
                        "%\"usage\"%");
        var backfilled = legacyDrafts.stream().mapToInt(draft -> backfill(jdbc, draft)).sum();
        log.info(
                "CJO token usage migration completed: database={}, columnsAdded={},"
                        + " draftsBackfilled={}",
                database,
                added,
                backfilled);
    }

    @Override
    public boolean canExecuteInTransaction() {
        return false;
    }

    private static ArrayList<String> ensureColumns(
            JdbcTemplate jdbc, String table, Map<String, String> columns) {
        var existing = columnNames(jdbc, table);
        var added = new ArrayList<String>();
        columns.forEach(
                (column, type) -> {
                    if (!existing.contains(column)) {
                        jdbc.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + type);
                        added.add(column);
                    }
                });
        return added;
    }

    private static Set<String> columnNames(JdbcTemplate jdbc, String table) {
        return jdbc.query(
                "SELECT * FROM " + table + " WHERE 1 = 0",
                (ResultSetExtractor<Set<String>>)
                        rows -> {
                            var metadata = rows.getMetaData();
                            var names = new HashSet<String>();
                            for (int index = 1; index <= metadata.getColumnCount(); index++) {
                                names.add(metadata.getColumnName(index).toLowerCase(Locale.ROOT));
                            }
                            return names;
                        });
    }

    private static int backfill(JdbcTemplate jdbc, LegacyDraft draft) {
        try {
            var node = JSON.readTree(draft.payload()).path("usage");
            if (!node.isObject()) {
                return 0;
            }
            var usage = JSON.treeToValue(node, LegacyUsage.class);
            if (usage.model() != null) {
                return jdbc.update(
                        """
                        UPDATE activations
                        SET generation_model = ?, prompt_tokens = ?, completion_tokens = ?,
                            total_tokens = ?, generation_usage = ?, updated_at = updated_at
                        WHERE id = ? AND generation_model IS NULL
                        """,
                        usage.model(),
                        usage.promptTokens(),
                        usage.completionTokens(),
                        usage.totalTokens(),
                        usage.details() == null ? null : JSON.writeValueAsString(usage.details()),
                        draft.id());
            }
        } catch (JsonProcessingException ex) {
            log.warn("Could not migrate legacy token usage for draft {}", draft.id());
        }
        return 0;
    }

    private record LegacyDraft(String id, String payload) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record LegacyUsage(
            String model,
            Integer promptTokens,
            Integer completionTokens,
            Integer totalTokens,
            JsonNode details) {}
}
