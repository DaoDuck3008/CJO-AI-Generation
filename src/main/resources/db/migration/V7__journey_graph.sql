CREATE TABLE journeys (
    id CHAR(36) PRIMARY KEY,
    campaign_id CHAR(36) NOT NULL,
    name VARCHAR(255) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'DRAFT',
    draft_revision BIGINT NOT NULL DEFAULT 0,
    draft_metadata JSON,
    published_metadata JSON,
    publication_id CHAR(36),
    published_at TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    KEY ix_journey_campaign_status (campaign_id, status),
    CONSTRAINT fk_journey_campaign FOREIGN KEY (campaign_id) REFERENCES campaigns (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE journey_nodes (
    journey_id CHAR(36) NOT NULL,
    graph_kind VARCHAR(16) NOT NULL,
    node_id CHAR(36) NOT NULL,
    type VARCHAR(32) NOT NULL,
    label VARCHAR(255),
    x DOUBLE NOT NULL,
    y DOUBLE NOT NULL,
    configuration JSON,
    PRIMARY KEY (journey_id, graph_kind, node_id),
    CONSTRAINT ck_journey_node_kind CHECK (graph_kind IN ('DRAFT', 'PUBLISHED')),
    CONSTRAINT fk_journey_node_journey FOREIGN KEY (journey_id) REFERENCES journeys (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE journey_edges (
    journey_id CHAR(36) NOT NULL,
    graph_kind VARCHAR(16) NOT NULL,
    source_node_id CHAR(36) NOT NULL,
    branch_key VARCHAR(36) NOT NULL,
    target_node_id CHAR(36),
    terminal BOOLEAN NOT NULL,
    PRIMARY KEY (journey_id, graph_kind, source_node_id, branch_key),
    KEY ix_journey_edge_target (journey_id, graph_kind, target_node_id),
    CONSTRAINT ck_journey_edge_destination CHECK (
        (terminal = 1 AND target_node_id IS NULL) OR
        (terminal = 0 AND target_node_id IS NOT NULL)
    ),
    CONSTRAINT fk_journey_edge_source FOREIGN KEY (journey_id, graph_kind, source_node_id)
        REFERENCES journey_nodes (journey_id, graph_kind, node_id),
    CONSTRAINT fk_journey_edge_target FOREIGN KEY (journey_id, graph_kind, target_node_id)
        REFERENCES journey_nodes (journey_id, graph_kind, node_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
