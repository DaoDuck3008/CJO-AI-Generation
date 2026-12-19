package com.example.cjoagent.layer.domain.model;

import java.util.List;

public record SegmentFilter(Mode mode, List<Condition> conditions) {
    public enum Mode {
        ALL,
        ANY
    }

    public enum Operator {
        EQ,
        NE,
        IN,
        GT,
        GTE,
        LT,
        LTE,
        EMPTY,
        NOT_EMPTY
    }

    public record Condition(long fieldId, Operator operator, List<String> values) {}

    public record EncodedCondition(long fieldId, Operator operator, List<Object> values) {}
}
