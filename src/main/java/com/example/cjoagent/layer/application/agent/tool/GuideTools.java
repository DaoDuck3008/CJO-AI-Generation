package com.example.cjoagent.layer.application.agent.tool;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import com.example.cjoagent.layer.application.agent.tool.AgentToolRegistry.Parameter;
import com.example.cjoagent.layer.application.agent.tool.AgentToolRegistry.Tool;

@Component
public class GuideTools {
    private final Map<String, String> topics = new LinkedHashMap<>();

    /** Tách tài liệu theo tiêu đề cấp hai để mỗi lần đọc một chủ đề. */
    public GuideTools() throws IOException {
        var guide =
                new ClassPathResource("agent/user-guide.md")
                        .getContentAsString(StandardCharsets.UTF_8);
        var sections = guide.split("(?m)^## ");
        for (int index = 1; index < sections.length; index++) {
            var parts = sections[index].split("\\R", 2);
            topics.put(parts[0].strip(), parts[1].strip());
        }
    }

    /** Công bố công cụ đọc hướng dẫn dành cho người dùng cuối. */
    List<Tool> definitions() {
        return List.of(
                new Tool(
                        "get_user_guide",
                        "Đọc hướng dẫn sử dụng cho người dùng. Dùng khi được hỏi quy trình, cách"
                                + " thao tác hoặc ý nghĩa một bước.",
                        Map.of(
                                "topic",
                                Parameter.choice(
                                        "Chủ đề cần đọc.",
                                        true,
                                        topics.keySet().toArray(String[]::new))),
                        input -> Map.of("guide", topics.get(input.get("topic").asText()))));
    }
}
