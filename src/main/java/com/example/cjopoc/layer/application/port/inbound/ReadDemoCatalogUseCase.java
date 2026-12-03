package com.example.cjopoc.layer.application.port.inbound;

import java.util.List;
import com.example.cjopoc.layer.domain.model.Campaign;
import com.example.cjopoc.layer.domain.model.DemoResources;

public interface ReadDemoCatalogUseCase {
    Catalog read();

    record Catalog(List<Campaign> campaigns, List<PromptReference> promptVersions, DemoResources resources) {}

    record PromptReference(long id, String version) {}
}
