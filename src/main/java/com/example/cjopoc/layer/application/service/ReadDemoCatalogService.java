package com.example.cjopoc.layer.application.service;

import com.example.cjopoc.layer.application.port.inbound.ReadDemoCatalogUseCase;
import com.example.cjopoc.layer.application.port.outbound.DemoResourcesPort;
import com.example.cjopoc.layer.application.port.outbound.DemoSeedRepositoryPort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ReadDemoCatalogService implements ReadDemoCatalogUseCase {
    private final DemoSeedRepositoryPort seedRepository;
    private final DemoResourcesPort resources;

    @Override
    public Catalog read() {
        var versions = seedRepository.findPromptVersions().stream()
                .map(prompt -> new PromptReference(prompt.id(), prompt.version()))
                .toList();
        var catalog = resources.read();
        return new Catalog(seedRepository.findCampaigns(), versions, catalog, CjoNodeCatalog.generationContract(catalog, true));
    }
}
