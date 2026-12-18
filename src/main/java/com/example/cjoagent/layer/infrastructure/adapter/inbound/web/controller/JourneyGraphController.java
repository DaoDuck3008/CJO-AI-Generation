package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.cjoagent.layer.application.service.JourneyGraphValidator;
import com.example.cjoagent.layer.application.service.JourneyTimeService;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation.Mode;
import com.fasterxml.jackson.databind.JsonNode;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/journey-graphs")
@RequiredArgsConstructor
public class JourneyGraphController {
    private final JourneyGraphValidator validator;
    private final JourneyGraphRequestReader reader;
    private final JourneyTimeService times;

    /** Kiểm tra graph đang chỉnh và trả lỗi theo graph, node hoặc nhánh. */
    @PostMapping("/validate")
    public JourneyGraphValidation validateGraph(@RequestBody JsonNode body) {
        var request = reader.read(body, ValidationRequest.class, "");
        if (request == null || request.mode() == null) {
            throw reader.invalidJson("mode", null);
        }
        return validator.validate(reader.readGraph(request.graph()), request.mode());
    }

    /** Đổi giờ do người dùng nhập theo múi giờ của Journey. */
    @PostMapping("/resolve-time")
    public TimeResponse resolveTime(@RequestBody JsonNode body) {
        var request = reader.read(body, ResolveTimeRequest.class, "");
        if (request == null) {
            throw reader.invalidJson("", null);
        }
        var resolved =
                times.resolveLocalTime(
                        request.timeZone(), request.localDateTime(), request.offset());
        return new TimeResponse(resolved.instant().toString(), resolved.offset());
    }

    public record TimeResponse(String utcIso, String offset) {}

    private record ValidationRequest(Mode mode, JsonNode graph) {}

    private record ResolveTimeRequest(String timeZone, String localDateTime, String offset) {}
}
