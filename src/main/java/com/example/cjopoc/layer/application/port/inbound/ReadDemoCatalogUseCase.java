package com.example.cjopoc.layer.application.port.inbound;

import java.util.List;
import java.util.Map;
import com.example.cjopoc.layer.domain.model.Campaign;
import com.example.cjopoc.layer.domain.model.DemoResources;

public interface ReadDemoCatalogUseCase {
    Catalog read();

    record Catalog(List<Campaign> campaigns, List<PromptReference> promptVersions,
                   DemoResources resources, Map<String, Object> generationContract) {}

    record PromptReference(long id, String version) {}
}
