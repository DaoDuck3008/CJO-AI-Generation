package com.example.cjoagent.layer.application.service;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.example.cjoagent.layer.application.exception.JourneyRequestException;
import com.example.cjoagent.layer.application.port.outbound.CampaignRepositoryPort;
import com.example.cjoagent.layer.domain.model.Campaign;
import com.example.cjoagent.layer.domain.model.PageQuery;
import com.example.cjoagent.layer.domain.model.PageResult;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CampaignService {
    private final CampaignRepositoryPort campaigns;

    /** Trả danh sách Campaign theo tên và trang yêu cầu. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PageResult<Campaign> list(PageQuery page) {
        return campaigns.listCampaigns(page);
    }

    /** Tìm Campaign theo UUID. */
    public Campaign get(UUID id) {
        return campaigns
                .findCampaign(id)
                .orElseThrow(
                        () ->
                                JourneyRequestException.missing(
                                        "CAMPAIGN_NOT_FOUND", "Không tìm thấy Campaign."));
    }

    /** Tạo Campaign với tên đã chuẩn hóa. */
    @Transactional
    public Campaign create(String name) {
        return campaigns.insertCampaign(
                new Campaign(UUID.randomUUID(), normalizeName(name, "name", "Campaign")));
    }

    /** Cập nhật tên Campaign, giữ nguyên ID và các Journey đi kèm. */
    @Transactional
    public Campaign update(UUID id, String name) {
        var normalized = normalizeName(name, "name", "Campaign");
        get(id);
        return campaigns.renameCampaign(new Campaign(id, normalized));
    }

    static String normalizeName(String raw, String field, String label) {
        var name = raw == null ? "" : raw.strip();
        if (name.isEmpty() || name.codePointCount(0, name.length()) > 255) {
            throw JourneyRequestException.invalid(
                    field, "Tên " + label + " cần từ 1 đến 255 ký tự.");
        }
        return name;
    }
}
