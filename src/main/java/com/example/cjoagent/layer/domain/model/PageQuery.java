package com.example.cjoagent.layer.domain.model;

public record PageQuery(String text, int page, int pageSize, Direction direction) {
    public enum Direction {
        ASC,
        DESC
    }

    public long offset() {
        return (page - 1L) * pageSize;
    }
}
