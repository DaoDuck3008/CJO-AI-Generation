package com.example.cjoagent.layer.application.port.outbound;

import java.util.Optional;
import java.util.UUID;

import com.example.cjoagent.layer.domain.model.Journey;
import com.example.cjoagent.layer.domain.model.PageQuery;
import com.example.cjoagent.layer.domain.model.PageResult;

public interface JourneyRepositoryPort {
    enum Sort {
        NAME,
        UPDATED_AT
    }

    enum PublicationFilter {
        ALL,
        DRAFT,
        PUBLISHED
    }

    enum AuditAction {
        DRAFT_CREATED,
        DRAFT_SAVED,
        DRAFT_OPENED
    }

    PageResult<Journey> listByCampaign(
            UUID campaignId, PageQuery page, Sort sort, PublicationFilter filter);

    PageResult<Journey> search(PageQuery page);

    Optional<Journey> find(UUID id);

    Optional<Journey> lock(UUID id);

    void insert(UUID id, UUID campaignId, String name);

    Journey advanceDraftRevision(UUID id);

    void appendDraftAudit(UUID id, long revision, AuditAction action, String requestId);
}
