package com.example.cjoagent.layer.infrastructure.adapter.outbound.mysql.jpa.repository;

import java.util.List;
import java.util.UUID;
import com.example.cjoagent.layer.infrastructure.adapter.outbound.mysql.jpa.entity.CampaignEntity;
import org.springframework.data.repository.Repository;

public interface CampaignJpaRepository extends Repository<CampaignEntity, UUID> {
    List<CampaignEntity> findAllByOrderByNameAsc();
}
