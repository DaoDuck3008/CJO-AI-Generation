package com.example.cjoagent.layer.application.port.outbound;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.example.cjoagent.layer.domain.model.Campaign;
import com.example.cjoagent.layer.domain.model.PageQuery;
import com.example.cjoagent.layer.domain.model.PageResult;
import com.example.cjoagent.layer.domain.model.PromptVersion;

public interface CampaignAndPromptRepositoryPort {
    List<Campaign> findCampaigns();

    PageResult<Campaign> listCampaigns(PageQuery page);

    Optional<Campaign> findCampaign(UUID id);

    Campaign insertCampaign(Campaign campaign);

    Campaign renameCampaign(Campaign campaign);

    List<PromptVersion> findPromptVersions();

    Optional<PromptVersion> findPromptVersion(long id);

    Optional<PromptVersion> lockPromptVersion(long id);

    boolean promptVersionIsInUse(long id);

    PromptVersion createPromptVersion(String version, String content);

    PromptVersion updatePromptContent(long id, String content);

    void deletePromptVersion(long id);
}
