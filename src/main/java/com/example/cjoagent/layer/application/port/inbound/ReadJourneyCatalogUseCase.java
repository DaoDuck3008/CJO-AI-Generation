package com.example.cjoagent.layer.application.port.inbound;

import java.util.List;
import java.util.Map;

import com.example.cjoagent.layer.domain.model.Campaign;
import com.example.cjoagent.layer.domain.model.JourneyResourceCatalog;

public interface ReadJourneyCatalogUseCase {
    Catalog readCatalog();

    record Catalog(
            List<Campaign> campaigns,
            List<PromptReference> promptVersions,
            JourneyResourceCatalog resources,
            Map<String, Object> generationContract) {}

    record PromptReference(long id, String version) {}
}
