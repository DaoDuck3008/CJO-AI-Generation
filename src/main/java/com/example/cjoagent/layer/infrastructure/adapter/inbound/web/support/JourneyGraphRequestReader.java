package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.support;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.ErrorResponseException;

import com.example.cjoagent.layer.application.support.JourneyGraphJsonReader;
import com.example.cjoagent.layer.application.support.JourneyGraphJsonReader.InvalidGraphJson;
import com.example.cjoagent.layer.domain.model.JourneyGraph;
import com.fasterxml.jackson.databind.JsonNode;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class JourneyGraphRequestReader {
    private final JourneyGraphJsonReader reader;

    public JourneyGraph readGraph(JsonNode body) {
        try {
            return reader.readGraph(body);
        } catch (InvalidGraphJson ex) {
            throw invalidJson(ex.field(), ex.getCause());
        }
    }

    public <T> T read(JsonNode tree, Class<T> type, String prefix) {
        try {
            return reader.read(tree, type, prefix);
        } catch (InvalidGraphJson ex) {
            throw invalidJson(ex.field(), ex.getCause());
        }
    }

    public ErrorResponseException invalidJson(String field, Throwable cause) {
        var problem =
                ProblemDetail.forStatusAndDetail(
                        HttpStatus.BAD_REQUEST, "Dữ liệu JSON của graph không đúng định dạng.");
        problem.setProperty("code", "INVALID_JSON");
        if (!field.isEmpty()) {
            problem.setProperty("field", field);
        }
        return new ErrorResponseException(HttpStatus.BAD_REQUEST, problem, cause);
    }
}
