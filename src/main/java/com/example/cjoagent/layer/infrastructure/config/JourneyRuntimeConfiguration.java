package com.example.cjoagent.layer.infrastructure.config;

import java.time.Clock;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class JourneyRuntimeConfiguration {
    @Bean
    com.example.cjoagent.layer.domain.model.JourneyRetryPolicy journeyRetryPolicy(
            @org.springframework.beans.factory.annotation.Value(
                            "${cjo.runtime.retry-delays:PT10S,PT30S,PT2M}")
                    String delays,
            @org.springframework.beans.factory.annotation.Value("${cjo.runtime.send-interval:PT1S}")
                    java.time.Duration interval) {
        return new com.example.cjoagent.layer.domain.model.JourneyRetryPolicy(
                java.util.Arrays.stream(delays.split(","))
                        .map(String::strip)
                        .map(java.time.Duration::parse)
                        .toList(),
                interval);
    }

    @Bean
    @ConditionalOnMissingBean(Clock.class)
    Clock journeyClock() {
        return Clock.systemUTC();
    }
}
