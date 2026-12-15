CREATE TABLE IF NOT EXISTS campaigns (
    id CHAR(36) PRIMARY KEY,
    name VARCHAR(255) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS prompt_versions (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    version VARCHAR(32) NOT NULL UNIQUE,
    content TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS activations (
    id CHAR(36) PRIMARY KEY,
    campaign_id CHAR(36) NOT NULL,
    prompt_version_id BIGINT NOT NULL,
    name VARCHAR(255),
    user_request TEXT NOT NULL,
    status VARCHAR(32) NOT NULL,
    generated_payload JSON,
    generation_error TEXT,
    generation_model VARCHAR(128),
    prompt_tokens INT,
    completion_tokens INT,
    total_tokens INT,
    generation_usage JSON,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_activation_campaign FOREIGN KEY (campaign_id) REFERENCES campaigns (id),
    CONSTRAINT fk_activation_prompt FOREIGN KEY (prompt_version_id) REFERENCES prompt_versions (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS activation_nodes (
    id CHAR(36) PRIMARY KEY,
    activation_id CHAR(36) NOT NULL,
    previous_id CHAR(36),
    previous_check BOOLEAN,
    category VARCHAR(32) NOT NULL,
    type VARCHAR(32) NOT NULL,
    name VARCHAR(255) NOT NULL,
    connector_id CHAR(36),
    credential_id CHAR(36),
    email_template_id CHAR(36),
    zns_template_id VARCHAR(128),
    configuration JSON,
    UNIQUE KEY uq_activation_node_link (activation_id, id),
    CONSTRAINT fk_node_activation FOREIGN KEY (activation_id) REFERENCES activations (id),
    CONSTRAINT fk_node_parent FOREIGN KEY (activation_id, previous_id)
        REFERENCES activation_nodes (activation_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
