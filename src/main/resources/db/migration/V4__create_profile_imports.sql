CREATE TABLE cdp_fields (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL UNIQUE,
    label VARCHAR(120) NOT NULL,
    field_type VARCHAR(16) NOT NULL,
    required BOOLEAN NOT NULL DEFAULT FALSE,
    active BOOLEAN NOT NULL DEFAULT TRUE
);

INSERT INTO cdp_fields (code, label, field_type, required) VALUES
    ('full_name', 'Họ tên', 'TEXT', TRUE),
    ('email', 'Email', 'TEXT', FALSE),
    ('phone', 'Điện thoại', 'TEXT', FALSE),
    ('city', 'Thành phố', 'TEXT', FALSE),
    ('scenario', 'Kịch bản mẫu', 'TEXT', FALSE),
    ('visit_count', 'Số lượt', 'INTEGER', FALSE),
    ('order_value', 'Giá trị đơn', 'DECIMAL', FALSE),
    ('subscribed', 'Đã đăng ký', 'BOOLEAN', FALSE),
    ('maintenance_date', 'Ngày bảo dưỡng', 'DATE', FALSE),
    ('appointment_at', 'Lịch tư vấn', 'DATETIME', FALSE);

CREATE TABLE profile_imports (
    id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
    source VARCHAR(8) NOT NULL,
    seed_version VARCHAR(64) UNIQUE,
    object_key VARCHAR(160) UNIQUE,
    checksum CHAR(64) NOT NULL,
    column_mapping JSON NOT NULL,
    ignored_columns JSON NOT NULL,
    schema_key CHAR(64) NOT NULL,
    status VARCHAR(16) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    confirmed_at TIMESTAMP(6) NULL,
    retry_at TIMESTAMP(6) NULL,
    last_error VARCHAR(255),
    INDEX ix_profile_import_queue (status, confirmed_at, id)
);

CREATE TABLE profile_import_rows (
    import_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    line_no INT NOT NULL,
    external_id VARCHAR(255),
    profile_id CHAR(64),
    status VARCHAR(16) NOT NULL,
    error_message VARCHAR(255),
    PRIMARY KEY (import_id, line_no),
    INDEX ix_profile_import_rows_pending (import_id, status, line_no),
    CONSTRAINT fk_profile_import_row FOREIGN KEY (import_id) REFERENCES profile_imports(id)
);
