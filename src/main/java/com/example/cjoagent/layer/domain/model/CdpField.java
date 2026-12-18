package com.example.cjoagent.layer.domain.model;

public record CdpField(long id, String code, String label, Type type, boolean required) {
    public enum Type {
        TEXT,
        INTEGER,
        DECIMAL,
        BOOLEAN,
        DATE,
        DATETIME;

        public String elasticType() {
            return switch (this) {
                case TEXT -> "keyword";
                case BOOLEAN -> "boolean";
                default -> "long";
            };
        }
    }
}
