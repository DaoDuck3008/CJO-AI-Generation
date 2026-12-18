package com.example.cjoagent.layer.infrastructure.adapter.outbound.mysql;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import java.util.UUID;

import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.example.cjoagent.layer.application.port.outbound.JourneyGraphRepositoryPort;
import com.example.cjoagent.layer.domain.enum_constant.ActivationNodeType;
import com.example.cjoagent.layer.domain.model.JourneyGraph;
import com.example.cjoagent.layer.domain.model.JourneyGraph.Edge;
import com.example.cjoagent.layer.domain.model.JourneyGraph.Kind;
import com.example.cjoagent.layer.domain.model.JourneyGraph.Metadata;
import com.example.cjoagent.layer.domain.model.JourneyGraph.Node;
import com.example.cjoagent.layer.domain.model.JourneyGraph.Position;
import com.example.cjoagent.layer.domain.model.JourneyNodeConfig;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

@Repository
@DependsOnDatabaseInitialization
@RequiredArgsConstructor
public class MySqlJourneyGraphRepository implements JourneyGraphRepositoryPort {
    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper json;

    /** Đọc metadata, node và cạnh trong cùng ảnh chụp MySQL. */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Optional<JourneyGraph> findGraph(UUID journeyId, Kind kind) {
        var key = graphKey(journeyId, kind);
        var metadata =
                jdbc
                        .query(
                                "SELECT "
                                        + metadataColumn(kind)
                                        + " FROM journeys WHERE id = :journeyId",
                                key,
                                (row, index) -> decode(row.getString(1), Metadata.class))
                        .stream()
                        .filter(java.util.Objects::nonNull)
                        .findFirst();
        return metadata.map(
                value ->
                        new JourneyGraph(
                                value,
                                jdbc.query(
                                        """
                                        SELECT node_id, type, label, x, y, configuration
                                        FROM journey_nodes WHERE journey_id = :journeyId AND graph_kind = :kind
                                        ORDER BY node_id
                                        """,
                                        key,
                                        (row, index) -> readNode(row)),
                                jdbc.query(
                                        """
                                        SELECT source_node_id, branch_key, target_node_id, terminal
                                        FROM journey_edges WHERE journey_id = :journeyId AND graph_kind = :kind
                                        ORDER BY source_node_id, branch_key
                                        """,
                                        key,
                                        (row, index) ->
                                                new Edge(
                                                        UUID.fromString(
                                                                row.getString("source_node_id")),
                                                        row.getString("branch_key"),
                                                        nullableUuid(
                                                                row.getString("target_node_id")),
                                                        row.getBoolean("terminal")))));
    }

    /** Khóa Journey và thay graph trong một giao dịch, giữ các cạnh hợp lệ qua khóa ngoại. */
    @Override
    @Transactional
    public void replaceGraph(UUID journeyId, Kind kind, JourneyGraph graph) {
        var key = graphKey(journeyId, kind);
        if (jdbc.queryForList(
                        "SELECT id FROM journeys WHERE id = :journeyId FOR UPDATE",
                        key,
                        String.class)
                .isEmpty()) {
            throw new IllegalArgumentException("Journey chưa tồn tại: " + journeyId);
        }
        var nodes =
                graph.nodes().stream()
                        .map(
                                node ->
                                        graphKey(journeyId, kind)
                                                .addValue("id", node.id().toString())
                                                .addValue("type", node.type().name())
                                                .addValue("label", node.label())
                                                .addValue("x", node.position().x())
                                                .addValue("y", node.position().y())
                                                .addValue(
                                                        "configuration",
                                                        encode(node.configuration())))
                        .toArray(MapSqlParameterSource[]::new);
        var edges =
                graph.edges().stream()
                        .map(
                                edge ->
                                        graphKey(journeyId, kind)
                                                .addValue("source", edge.sourceNodeId().toString())
                                                .addValue("branch", edge.branchKey())
                                                .addValue(
                                                        "target",
                                                        edge.targetNodeId() == null
                                                                ? null
                                                                : edge.targetNodeId().toString())
                                                .addValue("terminal", edge.terminal()))
                        .toArray(MapSqlParameterSource[]::new);
        var metadata = encode(graph.metadata());

        jdbc.update(
                "DELETE FROM journey_edges WHERE journey_id = :journeyId AND graph_kind = :kind",
                key);
        jdbc.update(
                "DELETE FROM journey_nodes WHERE journey_id = :journeyId AND graph_kind = :kind",
                key);
        if (nodes.length > 0) {
            jdbc.batchUpdate(
                    """
                    INSERT INTO journey_nodes (journey_id, graph_kind, node_id, type, label, x, y, configuration)
                    VALUES (:journeyId, :kind, :id, :type, :label, :x, :y, :configuration)
                    """,
                    nodes);
        }
        if (edges.length > 0) {
            jdbc.batchUpdate(
                    """
                    INSERT INTO journey_edges (journey_id, graph_kind, source_node_id, branch_key, target_node_id,
                        terminal)
                    VALUES (:journeyId, :kind, :source, :branch, :target, :terminal)
                    """,
                    edges);
        }
        jdbc.update(
                "UPDATE journeys SET "
                        + metadataColumn(kind)
                        + " = :metadata WHERE id = :journeyId",
                key.addValue("metadata", metadata));
    }

    private Node readNode(ResultSet row) throws SQLException {
        var type = ActivationNodeType.valueOf(row.getString("type"));
        return new Node(
                UUID.fromString(row.getString("node_id")),
                type,
                row.getString("label"),
                new Position(row.getDouble("x"), row.getDouble("y")),
                decode(row.getString("configuration"), JourneyNodeConfig.forType(type)));
    }

    private MapSqlParameterSource graphKey(UUID journeyId, Kind kind) {
        return new MapSqlParameterSource("journeyId", journeyId.toString())
                .addValue("kind", kind.name());
    }

    private String metadataColumn(Kind kind) {
        return switch (kind) {
            case DRAFT -> "draft_metadata";
            case PUBLISHED -> "published_metadata";
        };
    }

    private UUID nullableUuid(String value) {
        return value == null ? null : UUID.fromString(value);
    }

    private String encode(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Không mã hóa được graph hành trình.", ex);
        }
    }

    private <T> T decode(String value, Class<T> type) {
        if (value == null) {
            return null;
        }
        try {
            return json.readValue(value, type);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Không đọc được graph hành trình.", ex);
        }
    }
}
