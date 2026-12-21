package com.example.cjoagent.layer.application.port.outbound;

import java.util.Optional;
import java.util.UUID;

import com.example.cjoagent.layer.domain.model.Campaign;
import com.example.cjoagent.layer.domain.model.PageQuery;
import com.example.cjoagent.layer.domain.model.PageResult;

public interface CampaignRepositoryPort {
    PageResult<Campaign> listCampaigns(PageQuery page);

    Optional<Campaign> findCampaign(UUID id);

    Campaign insertCampaign(Campaign campaign);

    Campaign renameCampaign(Campaign campaign);
}
