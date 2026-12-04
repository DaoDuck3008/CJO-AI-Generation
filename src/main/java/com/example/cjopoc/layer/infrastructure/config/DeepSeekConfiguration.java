package com.example.cjopoc.layer.infrastructure.config;

import java.net.http.HttpClient;
import java.time.Duration;
import com.example.cjopoc.layer.infrastructure.adapter.outbound.deepseek.DeepSeekCjoGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "cjo.generation", name = "provider", havingValue = "deepseek")
public class DeepSeekConfiguration {
    @Bean
    DeepSeekCjoGenerator deepSeekCjoGenerator(
            RestClient.Builder builder,
            ObjectMapper json,
            @Value("${cjo.generation.deepseek.api-key}") String apiKey,
            @Value("${cjo.generation.deepseek.model}") String model,
            @Value("${cjo.generation.deepseek.max-tokens}") int maxTokens) {
        if (apiKey.isBlank()) {
            throw new IllegalStateException("Cần đặt DEEPSEEK_API_KEY để chạy chế độ deepseek.");
        }
        if (model.isBlank() || maxTokens < 1) {
            throw new IllegalStateException("Model DeepSeek và số token đầu ra phải hợp lệ.");
        }
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(60));
        var client = builder.baseUrl("https://api.deepseek.com").requestFactory(factory)
                .defaultHeaders(headers -> headers.setBearerAuth(apiKey.strip())).build();
        return new DeepSeekCjoGenerator(client, json, model, maxTokens);
    }
}
