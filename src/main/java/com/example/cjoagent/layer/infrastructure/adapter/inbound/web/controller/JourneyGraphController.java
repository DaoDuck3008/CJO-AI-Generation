package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller;

import java.time.Instant;
import java.util.List;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.cjoagent.layer.application.service.JourneySchedulePreviewService;
import com.example.cjoagent.layer.application.service.JourneyTimeService;
import com.example.cjoagent.layer.application.validation.JourneyGraphValidator;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation;
import com.example.cjoagent.layer.domain.model.JourneyNodeConfig;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request.ResolveTimeRequest;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request.SchedulePreviewRequest;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request.ValidateGraphRequest;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.response.ResolvedTimeResponse;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.support.JourneyGraphRequestReader;
import com.fasterxml.jackson.databind.JsonNode;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/journey-graphs")
@RequiredArgsConstructor
public class JourneyGraphController {
    private final JourneyGraphValidator validator;
    private final JourneyGraphRequestReader reader;
    private final JourneyTimeService times;
    private final JourneySchedulePreviewService schedules;

    /** Kiểm tra graph đang chỉnh và trả lỗi theo graph, node hoặc nhánh. */
    @PostMapping("/validate")
    public JourneyGraphValidation validateGraph(@RequestBody JsonNode body) {
        var request = reader.read(body, ValidateGraphRequest.class, "");
        if (request == null || request.mode() == null) {
            throw reader.invalidJson("mode", null);
        }
        return validator.validate(reader.readGraph(request.graph()), request.mode());
    }

    /** Đổi giờ do người dùng nhập theo múi giờ của Journey. */
    @PostMapping("/resolve-time")
    public ResolvedTimeResponse resolveTime(@RequestBody JsonNode body) {
        var request = reader.read(body, ResolveTimeRequest.class, "");
        if (request == null) {
            throw reader.invalidJson("", null);
        }
        var resolved =
                times.resolveLocalTime(
                        request.timeZone(), request.localDateTime(), request.offset());
        return new ResolvedTimeResponse(resolved.instant().toString(), resolved.offset());
    }

    /** Xem các kỳ sắp tới mà không thay đổi bản nháp. */
    @PostMapping("/schedule-preview")
    public List<JourneySchedulePreviewService.Occurrence> previewSchedule(
            @RequestBody JsonNode body) {
        var request = reader.read(body, SchedulePreviewRequest.class, "");
        if (request == null || request.starter() == null || request.starter().type() == null) {
            throw reader.invalidJson("starter", null);
        }
        var starter = request.starter();
        var config =
                reader.read(
                        starter.configuration(),
                        JourneyNodeConfig.forType(starter.type()),
                        "starter.configuration");
        return schedules.nextOccurrences(
                config,
                request.timeZone(),
                request.from() == null ? Instant.now() : request.from(),
                request.limit() == null ? 5 : request.limit());
    }
}
