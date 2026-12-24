package com.example.cjoagent.layer.application.exception;

public final class AgentRequestException extends RuntimeException {
    public enum Kind {
        NOT_FOUND,
        CONFLICT,
        BAD_REQUEST
    }

    private final Kind kind;
    private final String code;

    public AgentRequestException(Kind kind, String code, String message) {
        super(message);
        this.kind = kind;
        this.code = code;
    }

    public Kind kind() {
        return kind;
    }

    public String code() {
        return code;
    }
}
