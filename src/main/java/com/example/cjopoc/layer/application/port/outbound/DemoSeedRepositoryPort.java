package com.example.cjopoc.layer.application.port.outbound;

import java.util.List;
import com.example.cjopoc.layer.domain.model.Campaign;
import com.example.cjopoc.layer.domain.model.PromptVersion;

public interface DemoSeedRepositoryPort {
    List<Campaign> findCampaigns();

    List<PromptVersion> findPromptVersions();
}
