CREATE TABLE channel_connectors (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    channel VARCHAR(8) NOT NULL,
    code VARCHAR(64) NOT NULL,
    seed_key VARCHAR(64) UNIQUE,
    name VARCHAR(160) NOT NULL,
    provider VARCHAR(80) NOT NULL,
    secret_ref VARCHAR(128),
    demo BOOLEAN NOT NULL,
    UNIQUE (channel, code),
    UNIQUE (id, channel)
);

CREATE TABLE message_templates (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(64) NOT NULL,
    seed_key VARCHAR(64) UNIQUE,
    channel VARCHAR(8) NOT NULL,
    current_version INT NOT NULL,
    UNIQUE (channel, code),
    UNIQUE (id, channel)
);

CREATE TABLE template_versions (
    template_id BIGINT NOT NULL,
    version INT NOT NULL,
    channel VARCHAR(8) NOT NULL,
    connector_id BIGINT NOT NULL,
    content JSON NOT NULL,
    PRIMARY KEY (template_id, version),
    FOREIGN KEY (template_id, channel) REFERENCES message_templates(id, channel),
    FOREIGN KEY (connector_id, channel) REFERENCES channel_connectors(id, channel)
);
