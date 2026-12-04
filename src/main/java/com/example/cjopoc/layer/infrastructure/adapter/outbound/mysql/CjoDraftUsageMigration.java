package com.example.cjopoc.layer.infrastructure.adapter.outbound.mysql;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import com.example.cjopoc.layer.domain.model.CjoDraft.GenerationUsage;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.stereotype.Component;

@Component
@DependsOnDatabaseInitialization
@RequiredArgsConstructor
@Slf4j
class CjoDraftUsageMigration {
    private static final Map<String, String> USAGE_COLUMNS = Map.of(
            "generation_model", "VARCHAR(128)",
            "prompt_tokens", "INT",
            "completion_tokens", "INT",
            "total_tokens", "INT",
            "generation_usage", "JSON");

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    @PostConstruct
    void migrate() {
        var database = jdbc.execute((ConnectionCallback<String>) connection -> connection.getCatalog());
        var existing = columnNames();
        var added = new ArrayList<String>();
        USAGE_COLUMNS.forEach((column, type) -> {
            if (!existing.contains(column)) {
                try {
                    jdbc.execute("ALTER TABLE activations ADD COLUMN " + column + " " + type);
                    added.add(column);
                } catch (DataAccessException ex) {
                    if (!columnNames().contains(column)) {
                        throw ex;
                    }
                }
            }
        });
        var legacyDrafts = jdbc.query("""
                SELECT id, generated_payload FROM activations
                WHERE generation_model IS NULL AND generated_payload LIKE ?
                """, (row, index) -> new LegacyDraft(row.getString("id"), row.getString("generated_payload")),
                "%\"usage\"%");
        var backfilled = legacyDrafts.stream().mapToInt(this::backfill).sum();
        log.info("CJO token usage migration completed: database={}, columnsAdded={}, draftsBackfilled={}",
                database, added, backfilled);
    }

    private Set<String> columnNames() {
        return jdbc.query("SELECT * FROM activations WHERE 1 = 0", (ResultSetExtractor<Set<String>>) rows -> {
            var metadata = rows.getMetaData();
            var names = new HashSet<String>();
            for (int index = 1; index <= metadata.getColumnCount(); index++) {
                names.add(metadata.getColumnName(index).toLowerCase(Locale.ROOT));
            }
            return names;
        });
    }

    private int backfill(LegacyDraft draft) {
        try {
            var node = json.readTree(draft.payload()).path("usage");
            if (!node.isObject()) {
                return 0;
            }
            var usage = json.treeToValue(node, GenerationUsage.class);
            if (usage.model() != null) {
                return jdbc.update("""
                        UPDATE activations
                        SET generation_model = ?, prompt_tokens = ?, completion_tokens = ?,
                            total_tokens = ?, generation_usage = ?, updated_at = updated_at
                        WHERE id = ? AND generation_model IS NULL
                        """, usage.model(), usage.promptTokens(), usage.completionTokens(), usage.totalTokens(),
                        usage.details() == null ? null : json.writeValueAsString(usage.details()), draft.id());
            }
        } catch (JsonProcessingException ex) {
            log.warn("Could not migrate legacy token usage for draft {}", draft.id());
        }
        return 0;
    }

    private record LegacyDraft(String id, String payload) {}
}
