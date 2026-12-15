package com.example.cjoagent.layer.application.port.outbound;

import java.util.List;
import java.util.Optional;
import com.example.cjoagent.layer.domain.model.Campaign;
import com.example.cjoagent.layer.domain.model.PromptVersion;

public interface CampaignAndPromptRepositoryPort {
    List<Campaign> findCampaigns();

    List<PromptVersion> findPromptVersions();
    Optional<PromptVersion> findPromptVersion(long id);
    Optional<PromptVersion> lockPromptVersion(long id);
    boolean promptVersionIsInUse(long id);
    PromptVersion createPromptVersion(String version, String content);
    PromptVersion updatePromptContent(long id, String content);
    void deletePromptVersion(long id);
}
