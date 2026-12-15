package com.example.cjoagent.layer.infrastructure.adapter.outbound.local;

import java.io.IOException;
import com.example.cjoagent.layer.application.port.outbound.JourneyResourceCatalogPort;
import com.example.cjoagent.layer.domain.model.JourneyResourceCatalog;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
public class ClasspathSampleJourneyCatalog implements JourneyResourceCatalogPort {
    private final JourneyResourceCatalog resources;

    public ClasspathSampleJourneyCatalog(ObjectMapper objectMapper) throws IOException {
        try (var input = new ClassPathResource("sample-data/journey-catalog.json").getInputStream()) {
            resources = objectMapper.readValue(input, JourneyResourceCatalog.class);
        }
    }

    @Override
    public JourneyResourceCatalog read() {
        return resources;
    }
}
