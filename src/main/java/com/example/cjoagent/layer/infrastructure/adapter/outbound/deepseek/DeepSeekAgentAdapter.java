package com.example.cjoagent.layer.infrastructure.adapter.outbound.deepseek;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.NestedExceptionUtils;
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
    // Ngắn hơn lease 180 giây của lượt, đủ cho phản hồi dài không streaming.
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(150);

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
            @Value("${cjo.agent.deepseek.max-tokens:8000}") int maxTokens)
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
        factory.setReadTimeout(READ_TIMEOUT);
        this.client =
                builder.clone().baseUrl("https://api.deepseek.com").requestFactory(factory).build();
    }

    @Override
    public String model() {
        return model;
    }

    /** Gửi một request Chat Completions, giữ nguyên assistant message cho lượt tiếp theo. */
    @Override
    public Reply complete(List<JsonNode> history) {
        if (apiKey.isBlank() || model.isBlank() || maxTokens < 1) {
            throw new ModelFailure(
                    "AGENT_MODEL_NOT_CONFIGURED",
                    false,
                    null,
                    "Cần cấu hình API key, model và giới hạn token DeepSeek.",
                    null);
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
            throw httpFailure(ex.getStatusCode().value());
        } catch (RestClientException ex) {
            boolean timeout = NestedExceptionUtils.getRootCause(ex) instanceof HttpTimeoutException;
            // Yêu cầu quá hạn đọc đã chờ lâu, để người dùng quyết định thử lại.
            throw new ModelFailure(
                    timeout ? "AGENT_MODEL_TIMEOUT" : "AGENT_MODEL_UNAVAILABLE",
                    !timeout,
                    null,
                    "Không đọc được phản hồi từ DeepSeek.",
                    ex);
        }
        JsonNode choice = response == null ? null : response.path("choices").path(0);
        if (choice == null || !"assistant".equals(choice.path("message").path("role").asText())) {
            throw new ModelFailure(
                    "AGENT_MODEL_RESPONSE_INVALID",
                    false,
                    null,
                    "DeepSeek trả message không hợp lệ.",
                    null);
        }
        if ("insufficient_system_resource".equals(choice.path("finish_reason").asText())) {
            throw new ModelFailure(
                    "AGENT_MODEL_UNAVAILABLE", true, null, "DeepSeek ngắt do quá tải.", null);
        }
        JsonNode message = choice.path("message");
        return new Reply(message, choice.path("finish_reason").asText(), response.get("usage"));
    }

    private static ModelFailure httpFailure(int status) {
        boolean retryable = status == 429 || status >= 500;
        String code =
                switch (status) {
                    case 401, 403 -> "AGENT_MODEL_AUTH_FAILED";
                    case 402 -> "AGENT_MODEL_BALANCE_REQUIRED";
                    case 429 -> "AGENT_MODEL_RATE_LIMITED";
                    default -> retryable ? "AGENT_MODEL_UNAVAILABLE" : "AGENT_MODEL_REJECTED";
                };
        return new ModelFailure(code, retryable, status, "DeepSeek trả HTTP " + status + ".", null);
    }
}
