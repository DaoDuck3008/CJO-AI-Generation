package com.example.cjopoc.layer.infrastructure.adapter.outbound.local;

import java.io.IOException;
import com.example.cjopoc.layer.application.port.outbound.DemoResourcesPort;
import com.example.cjopoc.layer.domain.model.DemoResources;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
public class ClasspathDemoResources implements DemoResourcesPort {
    private final DemoResources resources;

    public ClasspathDemoResources(ObjectMapper objectMapper) throws IOException {
        try (var input = new ClassPathResource("demo/catalog.json").getInputStream()) {
            resources = objectMapper.readValue(input, DemoResources.class);
        }
    }

    @Override
    public DemoResources read() {
        return resources;
    }
}
