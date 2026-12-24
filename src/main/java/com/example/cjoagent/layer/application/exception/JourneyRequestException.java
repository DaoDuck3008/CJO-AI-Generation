package com.example.cjoagent.layer.application.exception;

import java.util.Map;

import lombok.Getter;
import lombok.experimental.Accessors;

@Getter
@Accessors(fluent = true)
public final class JourneyRequestException extends RuntimeException {
    public enum Kind {
        BAD_REQUEST,
        NOT_FOUND,
        CONFLICT,
        UNPROCESSABLE
    }

    private final Kind kind;
    private final String code;
    private final Map<String, ?> details;

    public JourneyRequestException(Kind kind, String code, String message, Map<String, ?> details) {
        super(message);
        this.kind = kind;
        this.code = code;
        this.details = Map.copyOf(details);
    }

    public static JourneyRequestException invalid(String field, String message) {
        return new JourneyRequestException(
                Kind.BAD_REQUEST, "INVALID_JOURNEY_INPUT", message, Map.of("field", field));
    }

    public static JourneyRequestException missing(String code, String message) {
        return new JourneyRequestException(Kind.NOT_FOUND, code, message, Map.of());
    }
}
