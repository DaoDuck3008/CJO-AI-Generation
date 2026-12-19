package com.example.cjoagent.layer.infrastructure.config;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import com.example.cjoagent.layer.infrastructure.adapter.outbound.deepseek.DeepSeekCjoGenerator;
import com.fasterxml.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods = false)
public class DeepSeekConfiguration {
    /** Kiểm tra cấu hình và tạo client với bearer token cùng thời hạn kết nối, đọc phản hồi. */
    @Bean
    DeepSeekCjoGenerator deepSeekCjoGenerator(
            RestClient.Builder builder,
            ObjectMapper json,
            @Value("${cjo.generation.deepseek.api-key}") String apiKey,
            @Value("${cjo.generation.deepseek.model}") String model,
            @Value("${cjo.generation.deepseek.max-tokens}") int maxTokens) {
        if (apiKey.isBlank()) {
            throw new IllegalStateException("Cần đặt DEEPSEEK_API_KEY để khởi động ứng dụng.");
        }
        if (model.isBlank() || maxTokens < 1) {
            throw new IllegalStateException("Model DeepSeek và số token đầu ra phải hợp lệ.");
        }
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(60));
        var client =
                builder.baseUrl("https://api.deepseek.com")
                        .requestFactory(factory)
                        .defaultHeaders(headers -> headers.setBearerAuth(apiKey.strip()))
                        .build();
        return new DeepSeekCjoGenerator(client, json, model, maxTokens);
    }
}
