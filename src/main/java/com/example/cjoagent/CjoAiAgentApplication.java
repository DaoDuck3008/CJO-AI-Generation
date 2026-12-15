package com.example.cjoagent;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class CjoAiAgentApplication {
    public static void main(String[] args) {
        SpringApplication.run(CjoAiAgentApplication.class, args);
    }
}
