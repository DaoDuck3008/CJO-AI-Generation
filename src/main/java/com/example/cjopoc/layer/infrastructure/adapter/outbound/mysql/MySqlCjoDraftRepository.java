package com.example.cjopoc.layer.infrastructure.adapter.outbound.mysql;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;
import com.example.cjopoc.layer.application.port.outbound.CjoDraftRepositoryPort;
import com.example.cjopoc.layer.domain.model.CjoDraft;
import com.example.cjopoc.layer.domain.model.CjoDraft.Preview;
import com.example.cjopoc.layer.domain.model.CjoDraft.Status;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@RequiredArgsConstructor
public class MySqlCjoDraftRepository implements CjoDraftRepositoryPort {
    private static final String SELECT_DRAFT = """
            SELECT id, campaign_id, prompt_version_id, user_request, status, generated_payload, generation_error
            FROM activations WHERE id = :id
            """;

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper json;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void create(CjoDraft draft) {
        jdbc.update("""
                INSERT INTO activations (id, campaign_id, prompt_version_id, user_request, status)
                VALUES (:id, :campaign, :prompt, :description, :status)
                """, idParameter(draft.id()).addValue("campaign", draft.campaignId().toString())
                .addValue("prompt", draft.promptVersionId()).addValue("description", draft.description())
                .addValue("status", draft.status().name()));
    }

    @Override
    public Optional<CjoDraft> find(UUID id) {
        return jdbc.query(SELECT_DRAFT, idParameter(id), this::readDraft).stream().findFirst();
    }

    @Override
    public Optional<CjoDraft> lockForConfirmation(UUID id) {
        return jdbc.query(SELECT_DRAFT + " FOR UPDATE", idParameter(id), this::readDraft).stream().findFirst();
    }

    @Override
    public boolean transition(UUID id, Status expected, Status next, Preview preview, String error) {
        var name = preview == null || preview.activationRequest() == null ? null : preview.activationRequest().name();
        return jdbc.update("""
                UPDATE activations SET status = :next, generated_payload = :payload,
                    generation_error = :error, name = COALESCE(:name, name), updated_at = CURRENT_TIMESTAMP
                WHERE id = :id AND status = :expected
                """, idParameter(id).addValue("next", next.name()).addValue("expected", expected.name())
                .addValue("payload", writeJson(preview)).addValue("error", error).addValue("name", name)) == 1;
    }

    @Override
    public void insertNodes(Preview preview) {
        for (var node : preview.nodeRequests()) {
            var body = node.body();
            jdbc.update("""
                    INSERT INTO activation_nodes (id, activation_id, previous_id, previous_check, category,
                        type, name, connector_id, credential_id, email_template_id, configuration)
                    VALUES (:id, :activation, :parent, :branch, :category,
                        :type, :name, :connector, :credential, :template, :config)
                    """, idParameter(node.referenceId()).addValue("activation", body.activationId().toString())
                    .addValue("parent", uuidText(body.previousId())).addValue("branch", body.previousCheck())
                    .addValue("category", body.category().name()).addValue("type", body.type().name())
                    .addValue("name", body.name()).addValue("connector", uuidText(body.connectorId()))
                    .addValue("credential", uuidText(body.credentialId()))
                    .addValue("template", uuidText(body.emailTemplateId()))
                    .addValue("config", writeJson(body.configuration())));
        }
    }

    private CjoDraft readDraft(ResultSet row, int index) throws SQLException {
        String payload = row.getString("generated_payload");
        try {
            return new CjoDraft(UUID.fromString(row.getString("id")), UUID.fromString(row.getString("campaign_id")),
                    row.getLong("prompt_version_id"), row.getString("user_request"),
                    Status.valueOf(row.getString("status")),
                    payload == null ? null : json.readValue(payload, Preview.class), row.getString("generation_error"));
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
