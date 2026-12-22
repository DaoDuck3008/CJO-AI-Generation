CREATE TABLE tracking_links (
    id CHAR(36) PRIMARY KEY,
    token CHAR(22) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    operation_id CHAR(36) NOT NULL,
    kind VARCHAR(8) NOT NULL,
    target_url VARCHAR(2048),
    created_at TIMESTAMP(6) NOT NULL,
    UNIQUE KEY uq_tracking_token (token),
    UNIQUE KEY uq_tracking_operation_kind (operation_id, kind),
    CONSTRAINT fk_tracking_operation FOREIGN KEY (operation_id) REFERENCES send_operations (id),
    CONSTRAINT ck_tracking_kind CHECK (kind IN ('VIEW', 'CLICK'))
);
