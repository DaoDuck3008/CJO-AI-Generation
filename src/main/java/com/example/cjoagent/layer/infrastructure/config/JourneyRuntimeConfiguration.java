package com.example.cjoagent.layer.infrastructure.config;

import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.example.cjoagent.layer.domain.model.JourneyRetryPolicy;

@Configuration(proxyBeanMethods = false)
public class JourneyRuntimeConfiguration {
    @Bean
    JourneyRetryPolicy journeyRetryPolicy(
            @Value("${cjo.runtime.retry-delays:PT10S,PT30S,PT2M}") String delays) {
        return new JourneyRetryPolicy(
                Arrays.stream(delays.split(",")).map(String::strip).map(Duration::parse).toList());
    }

    @Bean
    @ConditionalOnMissingBean(Clock.class)
    Clock journeyClock() {
        return Clock.systemUTC();
    }
}
