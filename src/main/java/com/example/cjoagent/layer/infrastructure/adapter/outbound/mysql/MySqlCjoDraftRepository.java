package com.example.cjoagent.layer.infrastructure.adapter.outbound.mysql;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;

import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.example.cjoagent.layer.application.port.outbound.CjoDraftRepositoryPort;
import com.example.cjoagent.layer.domain.model.CjoDraft;
import com.example.cjoagent.layer.domain.model.CjoDraft.GenerationUsage;
import com.example.cjoagent.layer.domain.model.CjoDraft.Preview;
import com.example.cjoagent.layer.domain.model.CjoDraft.Status;
import com.example.cjoagent.layer.domain.model.PromptVersion;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

@Repository
@DependsOnDatabaseInitialization
@RequiredArgsConstructor
public class MySqlCjoDraftRepository implements CjoDraftRepositoryPort {
    private static final String SELECT_DRAFT =
            """
            SELECT id, campaign_id, prompt_version_id, user_request, status, generated_payload, generation_error,
                generation_model, prompt_tokens, completion_tokens, total_tokens, generation_usage
            FROM activations WHERE id = :id
            """;

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper json;

    /** Khóa phiên bản prompt rồi tạo bản nháp trong giao dịch riêng trước khi đưa việc sinh vào hàng đợi. */
    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<PromptVersion> create(CjoDraft draft) {
        var selectedPrompt =
                jdbc
                        .query(
                                """
                                SELECT id, version, content FROM prompt_versions WHERE id = :id FOR UPDATE
                                """,
                                new MapSqlParameterSource("id", draft.promptVersionId()),
                                (row, index) ->
                                        new PromptVersion(
                                                row.getLong("id"),
                                                row.getString("version"),
                                                row.getString("content")))
                        .stream()
                        .findFirst();
        if (selectedPrompt.isEmpty()) {
            return Optional.empty();
        }
        jdbc.update(
                """
                INSERT INTO activations (id, campaign_id, prompt_version_id, user_request, status)
                VALUES (:id, :campaign, :prompt, :description, :status)
                """,
                idParameter(draft.id())
                        .addValue("campaign", draft.campaignId().toString())
                        .addValue("prompt", draft.promptVersionId())
                        .addValue("description", draft.description())
                        .addValue("status", draft.status().name()));
        return selectedPrompt;
    }

    /** Đọc bản nháp cùng JSON preview và số liệu sử dụng model theo UUID. */
    @Override
    public Optional<CjoDraft> find(UUID id) {
        return jdbc.query(SELECT_DRAFT, idParameter(id), this::readDraft).stream().findFirst();
    }

    /** Khóa hàng bản nháp để chỉ một giao dịch có thể xác nhận tại một thời điểm. */
    @Override
    public Optional<CjoDraft> lockForConfirmation(UUID id) {
        return jdbc.query(SELECT_DRAFT + " FOR UPDATE", idParameter(id), this::readDraft).stream()
                .findFirst();
    }

    /** Cập nhật có điều kiện theo trạng thái kỳ vọng để worker không ghi đè bước đã chuyển. */
    @Override
    public boolean transition(
            UUID id, Status expected, Status next, Preview preview, String error) {
        var name =
                preview == null || preview.activationRequest() == null
                        ? null
                        : preview.activationRequest().name();
        var usage = preview == null ? null : preview.usage();
        return jdbc.update(
                        """
                        UPDATE activations SET status = :next, generated_payload = :payload,
                            generation_error = :error, name = COALESCE(:name, name),
                            generation_model = COALESCE(:model, generation_model),
                            prompt_tokens = COALESCE(:promptTokens, prompt_tokens),
                            completion_tokens = COALESCE(:completionTokens, completion_tokens),
                            total_tokens = COALESCE(:totalTokens, total_tokens),
                            generation_usage = COALESCE(:usageDetails, generation_usage),
                            updated_at = CURRENT_TIMESTAMP
                        WHERE id = :id AND status = :expected
                        """,
                        idParameter(id)
                                .addValue("next", next.name())
                                .addValue("expected", expected.name())
                                .addValue(
                                        "payload",
                                        writeJson(preview == null ? null : preview.withUsage(null)))
                                .addValue("error", error)
                                .addValue("name", name)
                                .addValue("model", usage == null ? null : usage.model())
                                .addValue(
                                        "promptTokens", usage == null ? null : usage.promptTokens())
                                .addValue(
                                        "completionTokens",
                                        usage == null ? null : usage.completionTokens())
                                .addValue("totalTokens", usage == null ? null : usage.totalTokens())
                                .addValue(
                                        "usageDetails",
                                        usage == null ? null : writeJson(usage.details())))
                == 1;
    }

    /** Chèn node theo thứ tự cha trước con để khóa ngoại trong cùng bản nháp luôn hợp lệ. */
    @Override
    public void insertNodes(Preview preview) {
        for (var node : preview.nodeRequests()) {
            var body = node.body();
            jdbc.update(
                    """
                    INSERT INTO activation_nodes (id, activation_id, previous_id, previous_check, category,
                        type, name, connector_id, credential_id, email_template_id, zns_template_id, configuration)
                    VALUES (:id, :activation, :parent, :branch, :category,
                        :type, :name, :connector, :credential, :template, :znsTemplate, :config)
                    """,
                    idParameter(node.referenceId())
                            .addValue("activation", body.activationId().toString())
                            .addValue("parent", uuidText(body.previousId()))
                            .addValue("branch", body.previousCheck())
                            .addValue("category", body.category().name())
                            .addValue("type", body.type().name())
                            .addValue("name", body.name())
                            .addValue("connector", uuidText(body.connectorId()))
                            .addValue("credential", uuidText(body.credentialId()))
                            .addValue("template", uuidText(body.emailTemplateId()))
                            .addValue("znsTemplate", body.znsTemplateId())
                            .addValue("config", writeJson(body.configuration())));
        }
    }

    /** Đọc preview đã lưu và ghép số liệu sử dụng model từ các cột riêng của MySQL. */
    private CjoDraft readDraft(ResultSet row, int index) throws SQLException {
        String payload = row.getString("generated_payload");
        try {
            var preview = payload == null ? null : json.readValue(payload, Preview.class);
            var model = row.getString("generation_model");
            var promptTokens = row.getObject("prompt_tokens", Integer.class);
            var completionTokens = row.getObject("completion_tokens", Integer.class);
            var totalTokens = row.getObject("total_tokens", Integer.class);
            var details = row.getString("generation_usage");
            if (preview != null
                    && (model != null
                            || promptTokens != null
                            || completionTokens != null
                            || totalTokens != null
                            || details != null)) {
                preview =
                        preview.withUsage(
                                new GenerationUsage(
                                        model,
                                        promptTokens,
                                        completionTokens,
                                        totalTokens,
                                        details == null ? null : json.readTree(details)));
            }
            return new CjoDraft(
                    UUID.fromString(row.getString("id")),
                    UUID.fromString(row.getString("campaign_id")),
                    row.getLong("prompt_version_id"),
                    row.getString("user_request"),
                    Status.valueOf(row.getString("status")),
                    preview,
                    row.getString("generation_error"));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not read the stored CJO preview", ex);
        }
    }

    private String writeJson(Object value) {
        try {
            return value == null ? null : json.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not encode the CJO preview", ex);
        }
    }

    private MapSqlParameterSource idParameter(UUID id) {
        return new MapSqlParameterSource("id", id.toString());
    }

    private String uuidText(UUID id) {
        return id == null ? null : id.toString();
    }
}
