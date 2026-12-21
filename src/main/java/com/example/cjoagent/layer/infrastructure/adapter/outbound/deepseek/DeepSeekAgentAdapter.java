package com.example.cjoagent.layer.infrastructure.adapter.outbound.deepseek;

import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.example.cjoagent.layer.application.agent.tool.AgentToolRegistry;
import com.example.cjoagent.layer.application.port.outbound.AgentModelPort;
import com.fasterxml.jackson.databind.JsonNode;

@Component
public class DeepSeekAgentAdapter implements AgentModelPort {
    private final RestClient client;
    private final AgentToolRegistry registry;
    private final String systemPrompt;
    private final String apiKey;
    private final String model;
    private final int maxTokens;

    public DeepSeekAgentAdapter(
            RestClient.Builder builder,
            AgentToolRegistry registry,
            @Value("${cjo.agent.deepseek.api-key:${DEEPSEEK_API_KEY:}}") String apiKey,
            @Value("${cjo.agent.deepseek.model:${DEEPSEEK_MODEL:deepseek-flash}}") String model,
            @Value("${cjo.agent.deepseek.max-tokens:2000}") int maxTokens)
            throws IOException {
        this.registry = registry;
        this.apiKey = apiKey.strip();
        this.model = model.strip();
        this.maxTokens = maxTokens;
        this.systemPrompt =
                new ClassPathResource("agent/system-prompt.txt")
                        .getContentAsString(StandardCharsets.UTF_8)
                        .strip();
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(60));
        this.client =
                builder.clone().baseUrl("https://api.deepseek.com").requestFactory(factory).build();
    }

    /** Gửi một request Chat Completions, giữ nguyên assistant message cho lượt tiếp theo. */
    @Override
    public Reply complete(List<JsonNode> history) {
        if (apiKey.isBlank() || model.isBlank() || maxTokens < 1) {
            throw new IllegalStateException(
                    "Cần cấu hình API key, model và giới hạn token DeepSeek.");
        }
        List<Object> messages = new ArrayList<>(history.size() + 1);
        messages.add(Map.of("role", "system", "content", systemPrompt));
        messages.addAll(history);
        var payload =
                Map.of(
                        "model",
                        model,
                        "messages",
                        messages,
                        "tools",
                        registry.definitions(),
                        "thinking",
                        Map.of("type", "disabled"),
                        "max_tokens",
                        maxTokens,
                        "stream",
                        false);

        JsonNode response;
        try {
            response =
                    client.post()
                            .uri("/chat/completions")
                            .headers(headers -> headers.setBearerAuth(apiKey))
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(payload)
                            .retrieve()
                            .body(JsonNode.class);
        } catch (RestClientResponseException ex) {
            throw new IllegalStateException(
                    "DeepSeek trả HTTP " + ex.getStatusCode().value() + ".");
        } catch (RestClientException ex) {
            throw new IllegalStateException("Không đọc được phản hồi từ DeepSeek.");
        }
        if (response == null) {
            throw new IllegalStateException("DeepSeek trả phản hồi rỗng.");
        }
        JsonNode choice = response.path("choices").path(0);
        JsonNode message = choice.path("message");
        if (!message.isObject() || !"assistant".equals(message.path("role").asText())) {
            throw new IllegalStateException("DeepSeek trả message không hợp lệ.");
        }
        return new Reply(message, choice.path("finish_reason").asText(), response.get("usage"));
    }
}
