package com.example.cjoagent.layer.infrastructure.config;

import java.time.Clock;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class JourneyRuntimeConfiguration {
    @Bean
    @ConditionalOnMissingBean(Clock.class)
    Clock journeyClock() {
        return Clock.systemUTC();
    }
}
