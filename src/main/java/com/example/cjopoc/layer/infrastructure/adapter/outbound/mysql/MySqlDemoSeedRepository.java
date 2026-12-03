package com.example.cjopoc.layer.infrastructure.adapter.outbound.mysql;

import java.util.List;
import com.example.cjopoc.layer.application.port.outbound.DemoSeedRepositoryPort;
import com.example.cjopoc.layer.domain.model.Campaign;
import com.example.cjopoc.layer.domain.model.PromptVersion;
import com.example.cjopoc.layer.infrastructure.adapter.outbound.mysql.jpa.repository.CampaignJpaRepository;
import com.example.cjopoc.layer.infrastructure.adapter.outbound.mysql.jpa.repository.PromptVersionJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class MySqlDemoSeedRepository implements DemoSeedRepositoryPort {
    private final CampaignJpaRepository campaigns;
    private final PromptVersionJpaRepository prompts;

    @Override
    public List<Campaign> findCampaigns() {
        return campaigns.findAllByOrderByNameAsc().stream()
                .map(row -> new Campaign(row.getId(), row.getName()))
                .toList();
    }

    @Override
    public List<PromptVersion> findPromptVersions() {
        return prompts.findAllByOrderByIdDesc().stream()
                .map(row -> new PromptVersion(row.getId(), row.getVersion(), row.getContent()))
                .toList();
    }
}
