package com.example.cjoagent.layer.application.agent.tool;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import com.example.cjoagent.layer.application.exception.JourneyRequestException;
import com.example.cjoagent.layer.application.port.outbound.ProfileImportRepositoryPort;
import com.example.cjoagent.layer.application.service.SegmentService;
import com.example.cjoagent.layer.application.support.JourneyGraphJsonReader.InvalidGraphJson;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class AgentToolRegistry {
    private final ObjectMapper json;
    private final Map<String, Tool> tools = new LinkedHashMap<>();
    private final ProposalTools proposals;
    private final JourneyTools journeys;

    public AgentToolRegistry(
            ObjectMapper json,
            CatalogTools catalog,
            JourneyTools journeys,
            JourneyRunTools runs,
            ProposalTools proposals,
            GuideTools guide) {
        this.json = json;
        this.proposals = proposals;
        this.journeys = journeys;
        var definitions =
                Stream.of(
                                catalog.definitions(),
                                journeys.definitions(),
                                runs.definitions(),
                                proposals.definitions(),
                                guide.definitions())
                        .flatMap(List::stream)
                        .toList();
        for (Tool tool : definitions) {
            if (tools.putIfAbsent(tool.name(), tool) != null) {
                throw new IllegalStateException("Trùng tên công cụ: " + tool.name());
            }
        }
    }

    /** Tạo định nghĩa function từ cùng danh sách tham số dùng để kiểm tra đầu vào. */
    public List<Map<String, Object>> definitions() {
        return tools.values().stream().map(Tool::definition).toList();
    }

    /** Chạy công cụ đọc đã đăng ký và trả kết quả hoặc mã lỗi có thể đưa vào hội thoại. */
    public JsonNode execute(String name, String arguments) {
        return execute(name, arguments, null, null);
    }

    /** Xử lý tool với ngữ cảnh lượt và mã gọi tool do backend xác lập. */
    public JsonNode execute(
            String name,
            String arguments,
            com.example.cjoagent.layer.domain.model.AgentTurn.Claim claim,
            String callId) {
        Tool tool = tools.get(name);
        if (tool == null) {
            return error("UNKNOWN_TOOL", "Công cụ chưa được đăng ký.");
        }
        int limit = tool.parameters().containsKey("graph") ? 65_536 : 4096;
        if (arguments == null || arguments.length() > limit) {
            return error("INVALID_ARGUMENTS", "Cần đối tượng JSON không quá " + limit + " ký tự.");
        }

        JsonNode input;
        try {
            input =
                    json.reader()
                            .with(
                                    DeserializationFeature.FAIL_ON_TRAILING_TOKENS,
                                    DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
                            .readTree(arguments);
        } catch (JsonProcessingException ex) {
            return error("INVALID_ARGUMENTS", "Tham số phải là JSON hợp lệ.");
        }

        if (input == null || !input.isObject()) {
            return error("INVALID_ARGUMENTS", "Tham số phải là một đối tượng JSON.");
        }

        var names = input.fieldNames();
        while (names.hasNext()) {
            if (!tool.parameters().containsKey(names.next())) {
                return error("INVALID_ARGUMENTS", "Có tham số nằm ngoài định nghĩa công cụ.");
            }
        }
        for (var entry : tool.parameters().entrySet()) {
            if (!entry.getValue().accepts(input.get(entry.getKey()))) {
                return error(
                        "INVALID_ARGUMENTS",
                        "Kiểm tra kiểu và giới hạn của " + entry.getKey() + ".");
            }
        }

        // thực thi theo tool được gọi
        try {
            // Tool ghi dữ liệu cần ngữ cảnh lượt chat do backend xác lập.
            Object result =
                    switch (name) {
                        case "propose_journey" -> proposals.propose(input, claim, callId);
                        case "get_proposal" -> proposals.read(input, claim);
                        case "update_proposal" -> proposals.update(input, claim);
                        case "open_journey_draft" -> journeys.openDraft(input, claim);
                        default -> tool.handler().apply(input);
                    };
            return json.valueToTree(Map.of("ok", true, "data", result));
        } catch (SegmentService.NotFound | ProfileImportRepositoryPort.Missing ex) {
            return error("RESOURCE_NOT_FOUND", "Không tìm thấy tài nguyên phù hợp.");
        } catch (InvalidGraphJson ex) {
            return json.valueToTree(
                    Map.of(
                            "ok",
                            false,
                            "error",
                            Map.of(
                                    "code",
                                    "INVALID_JSON",
                                    "message",
                                    ex.getMessage(),
                                    "path",
                                    ex.field())));
        } catch (JourneyRequestException ex) {
            return json.valueToTree(
                    Map.of(
                            "ok",
                            false,
                            "error",
                            Map.of(
                                    "code",
                                    ex.code(),
                                    "message",
                                    ex.getMessage(),
                                    "details",
                                    ex.details())));
        } catch (RuntimeException ex) {
            log.error("Agent tool failed tool={}", tool.name(), ex);
            return error("TOOL_FAILED", "Tra cứu tài nguyên thất bại.");
        }
    }

    private JsonNode error(String code, String message) {
        return json.valueToTree(
                Map.of("ok", false, "error", Map.of("code", code, "message", message)));
    }

    record Tool(
            String name,
            String description,
            Map<String, Parameter> parameters,
            Function<JsonNode, Object> handler) {
        private Map<String, Object> definition() {
            var properties = new LinkedHashMap<String, Object>();
            parameters.forEach((name, parameter) -> properties.put(name, parameter.schema()));
            var required =
                    parameters.entrySet().stream()
                            .filter(entry -> entry.getValue().required())
                            .map(Map.Entry::getKey)
                            .toList();
            return Map.of(
                    "type",
                    "function",
                    "function",
                    Map.of(
                            "name",
                            name,
                            "description",
                            description,
                            "parameters",
                            Map.of(
                                    "type",
                                    "object",
                                    "properties",
                                    properties,
                                    "required",
                                    required,
                                    "additionalProperties",
                                    false)));
        }
    }

    record Parameter(boolean required, Map<String, Object> schema, Predicate<JsonNode> validation) {
        static Parameter text(String description, int maxLength) {
            return new Parameter(
                    false,
                    Map.of("type", "string", "description", description, "maxLength", maxLength),
                    value ->
                            value.isTextual()
                                    && value.textValue()
                                                    .codePointCount(0, value.textValue().length())
                                            <= maxLength);
        }

        static Parameter positiveInteger(String description, boolean required, long maximum) {
            return integer(description, required, 1, maximum);
        }

        static Parameter integer(String description, boolean required, long minimum, long maximum) {
            return new Parameter(
                    required,
                    Map.of(
                            "type",
                            "integer",
                            "description",
                            description,
                            "minimum",
                            minimum,
                            "maximum",
                            maximum),
                    value ->
                            value.isIntegralNumber()
                                    && value.canConvertToLong()
                                    && value.longValue() >= minimum
                                    && value.longValue() <= maximum);
        }

        static Parameter uuid(String description, boolean required) {
            String pattern = "^[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}$";
            return new Parameter(
                    required,
                    Map.of("type", "string", "description", description, "pattern", pattern),
                    value -> value.isTextual() && value.textValue().matches(pattern));
        }

        static Parameter choice(String description, boolean required, String... options) {
            var values = List.of(options);
            return new Parameter(
                    required,
                    Map.of("type", "string", "description", description, "enum", values),
                    value -> value.isTextual() && values.contains(value.textValue()));
        }

        private boolean accepts(JsonNode value) {
            return value == null ? !required : validation.test(value);
        }
    }
}
