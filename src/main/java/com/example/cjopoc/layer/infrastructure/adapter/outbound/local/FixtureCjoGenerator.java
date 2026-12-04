package com.example.cjopoc.layer.infrastructure.adapter.outbound.local;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import com.example.cjopoc.layer.application.port.outbound.CjoGenerationPort;
import com.example.cjopoc.layer.domain.model.CjoDraft.Outcome;
import com.example.cjopoc.layer.domain.model.DemoResources;
import com.example.cjopoc.layer.domain.model.PromptVersion;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "cjo.generation", name = "provider", havingValue = "fixture", matchIfMissing = true)
public class FixtureCjoGenerator implements CjoGenerationPort {
    private final Map<String, Result> results;

    public FixtureCjoGenerator(ObjectMapper json) throws IOException {
        var byDescription = new HashMap<String, Result>();
        try (var input = new ClassPathResource("demo/mock-generation.json").getInputStream()) {
            var fixtures = json.readValue(input, new TypeReference<List<Fixture>>() {});
            for (var fixture : fixtures) {
                if (byDescription.putIfAbsent(fixture.description(), fixture.result()) != null) {
                    throw new IllegalStateException("Duplicate mock CJO input");
                }
            }
        }
        results = Map.copyOf(byDescription);
    }

    @Override
    public Result generate(String description, PromptVersion prompt, DemoResources resources) {
        return results.getOrDefault(description, new Result(Outcome.NEEDS_INPUT, null, null, List.of(),
                List.of("Chế độ giả lập chỉ nhận mô tả mẫu từ demo/cases.")));
    }

    private record Fixture(String description, Result result) {}
}
