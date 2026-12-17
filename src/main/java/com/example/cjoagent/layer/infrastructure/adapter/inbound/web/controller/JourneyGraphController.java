package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller;

import com.example.cjoagent.layer.application.service.JourneyGraphValidator;
import com.example.cjoagent.layer.domain.enum_constant.ActivationNodeType;
import com.example.cjoagent.layer.domain.model.JourneyGraph;
import com.example.cjoagent.layer.domain.model.JourneyGraph.Edge;
import com.example.cjoagent.layer.domain.model.JourneyGraph.Metadata;
import com.example.cjoagent.layer.domain.model.JourneyGraph.Node;
import com.example.cjoagent.layer.domain.model.JourneyGraph.Position;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation.Mode;
import com.example.cjoagent.layer.domain.model.JourneyNodeConfig;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.deser.std.StdScalarDeserializer;
import com.fasterxml.jackson.databind.module.SimpleModule;
import java.io.IOException;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/journey-graphs")
public class JourneyGraphController {
    private final JourneyGraphValidator validator;
    private final ObjectMapper graphJson;

    public JourneyGraphController(JourneyGraphValidator validator, ObjectMapper json) {
        this.validator = validator;
        // Kiểm tra kiểu nghiêm ngặt riêng ở API graph để giữ hợp đồng của các API cũ.
        this.graphJson = json.copy()
                .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
                .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
                .enable(DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS,
                        DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES,
                        DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .registerModule(new SimpleModule().addDeserializer(Instant.class, new IsoInstantDeserializer()));
    }

    /** Kiểm tra graph đang chỉnh và trả lỗi theo graph, node hoặc nhánh. */
    @PostMapping("/validate")
    public JourneyGraphValidation validateGraph(@RequestBody JsonNode body) {
        var request = read(body, ValidationRequest.class, "");
        if (request == null || request.mode() == null) throw invalidJson("mode", null);
        var graph = request.graph();
        if (graph == null) throw invalidJson("graph", null);
        if (graph.nodes() == null) throw invalidJson("graph.nodes", null);
        if (graph.edges() == null) throw invalidJson("graph.edges", null);

        var nodes = new ArrayList<Node>();
        for (int index = 0; index < graph.nodes().size(); index++) {
            var input = graph.nodes().get(index);
            if (input == null) {
                nodes.add(null);
                continue;
            }
            JourneyNodeConfig config = null;
            if (input.type() != null && input.configuration() != null && !input.configuration().isNull()) {
                config = read(input.configuration(), JourneyNodeConfig.forType(input.type()),
                        "graph.nodes." + index + ".configuration");
            }
            nodes.add(new Node(input.id(), input.type(), input.label(), input.position(), config));
        }
        var metadata = new Metadata(graph.timeZone(), graph.segmentIds(), Map.of());
        return validator.validate(new JourneyGraph(metadata, nodes, graph.edges()), request.mode());
    }

    private <T> T read(JsonNode tree, Class<T> type, String prefix) {
        try {
            return graphJson.treeToValue(tree, type);
        } catch (JsonProcessingException ex) {
            var path = new ArrayList<String>();
            if (!prefix.isEmpty()) path.add(prefix);
            if (ex instanceof JsonMappingException mapping) {
                for (var field : mapping.getPath()) {
                    if (field.getFieldName() != null) {
                        path.add(field.getFieldName());
                    } else if (field.getIndex() >= 0) {
                        path.add(Integer.toString(field.getIndex()));
                    }
                }
            }
            throw invalidJson(String.join(".", path), ex);
        }
    }

    private ErrorResponseException invalidJson(String field, Throwable cause) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "Dữ liệu JSON của graph không đúng định dạng.");
        problem.setProperty("code", "INVALID_JSON");
        if (!field.isEmpty()) problem.setProperty("field", field);
        return new ErrorResponseException(HttpStatus.BAD_REQUEST, problem, cause);
    }

    private record ValidationRequest(Mode mode, GraphRequest graph) {}

    private record GraphRequest(String timeZone, List<Long> segmentIds, List<NodeRequest> nodes, List<Edge> edges) {}

    private record NodeRequest(UUID id, ActivationNodeType type, String label, Position position,
                               JsonNode configuration) {}

    private static final class IsoInstantDeserializer extends StdScalarDeserializer<Instant> {
        private IsoInstantDeserializer() {
            super(Instant.class);
        }

        @Override
        public Instant deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.hasToken(JsonToken.VALUE_STRING)) {
                return (Instant) context.handleUnexpectedToken(Instant.class, parser);
            }
            try {
                return Instant.parse(parser.getText());
            } catch (DateTimeParseException ex) {
                throw context.weirdStringException(parser.getText(), Instant.class,
                        "Dùng thời điểm ISO 8601 có múi giờ hoặc độ lệch UTC.");
            }
        }
    }
}
