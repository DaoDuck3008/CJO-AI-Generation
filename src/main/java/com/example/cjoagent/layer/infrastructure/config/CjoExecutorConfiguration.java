package com.example.cjoagent.layer.infrastructure.config;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CjoExecutorConfiguration {
    @Bean(destroyMethod = "shutdown")
    ExecutorService cjoExecutor() {
        return new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(8),
                work -> Thread.ofPlatform().name("cjo-generation").unstarted(work));
    }
}
