package com.example.cjoagent.layer.application.agent.tool;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.example.cjoagent.layer.application.agent.tool.AgentToolRegistry.Parameter;
import com.example.cjoagent.layer.application.agent.tool.AgentToolRegistry.Tool;
import com.example.cjoagent.layer.application.service.JourneyDraftService;
import com.example.cjoagent.layer.application.service.JourneyRunQueryService;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class JourneyRunTools {
    private final JourneyDraftService drafts;
    private final JourneyRunQueryService queries;

    /** Đọc thống kê kỳ chạy và từng node ở mức tổng hợp. */
    List<Tool> definitions() {
        var journeyId = Parameter.uuid("ID Journey.", true);
        return List.of(
                new Tool(
                        "get_journey_runs",
                        "Liệt kê kỳ chạy mới nhất trước. Dùng nextOffset để đọc tiếp.",
                        Map.of(
                                "journeyId",
                                journeyId,
                                "offset",
                                Parameter.integer(
                                        "Vị trí bắt đầu, mặc định 0.", false, 0, Integer.MAX_VALUE),
                                "limit",
                                Parameter.positiveInteger(
                                        "Số kỳ mỗi trang, mặc định 10.", false, 25)),
                        input -> {
                            var journey = UUID.fromString(input.get("journeyId").asText());
                            drafts.get(journey);
                            return queries.runs(
                                    journey,
                                    null,
                                    null,
                                    null,
                                    input.path("offset").asInt(0),
                                    input.path("limit").asInt(10));
                        }),
                new Tool(
                        "get_journey_run_detail",
                        "Đọc số liệu tổng hợp của kỳ chạy và các node.",
                        Map.of(
                                "journeyId",
                                journeyId,
                                "runId",
                                Parameter.uuid("ID kỳ chạy.", true)),
                        input ->
                                queries.detail(
                                        UUID.fromString(input.get("journeyId").asText()),
                                        UUID.fromString(input.get("runId").asText()))));
    }
}
