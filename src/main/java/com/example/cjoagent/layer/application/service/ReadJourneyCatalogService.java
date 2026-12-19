package com.example.cjoagent.layer.application.service;

import org.springframework.stereotype.Service;

import com.example.cjoagent.layer.application.port.inbound.ReadJourneyCatalogUseCase;
import com.example.cjoagent.layer.application.port.outbound.CampaignAndPromptRepositoryPort;
import com.example.cjoagent.layer.application.port.outbound.JourneyResourceCatalogPort;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ReadJourneyCatalogService implements ReadJourneyCatalogUseCase {
    private final CampaignAndPromptRepositoryPort campaignsAndPrompts;
    private final JourneyResourceCatalogPort resources;

    /** Gộp danh mục tài nguyên MySQL với campaign, phiên bản prompt và hợp đồng sinh để trả cho API. */
    @Override
    public Catalog readCatalog() {
        var versions =
                campaignsAndPrompts.findPromptVersions().stream()
                        .map(prompt -> new PromptReference(prompt.id(), prompt.version()))
                        .toList();
        var catalog = resources.read();
        return new Catalog(
                campaignsAndPrompts.findCampaigns(),
                versions,
                catalog,
                CjoNodeCatalog.generationContract(catalog, true));
    }
}
