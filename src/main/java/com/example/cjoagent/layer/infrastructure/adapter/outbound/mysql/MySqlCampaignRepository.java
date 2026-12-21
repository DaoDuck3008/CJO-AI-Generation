package com.example.cjoagent.layer.infrastructure.adapter.outbound.mysql;

import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.example.cjoagent.layer.application.port.outbound.CampaignRepositoryPort;
import com.example.cjoagent.layer.domain.model.Campaign;
import com.example.cjoagent.layer.domain.model.PageQuery;
import com.example.cjoagent.layer.domain.model.PageResult;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class MySqlCampaignRepository implements CampaignRepositoryPort {
    private final JdbcTemplate jdbc;

    /** Tìm theo chuỗi tên nguyên văn và phân trang theo tên, ID. */
    @Override
    public PageResult<Campaign> listCampaigns(PageQuery page) {
        var where = " FROM campaigns WHERE LOCATE(?, name) > 0";
        long total = jdbc.queryForObject("SELECT COUNT(*)" + where, Long.class, page.text());
        var items =
                jdbc.query(
                        "SELECT id, name"
                                + where
                                + " ORDER BY name "
                                + page.direction().name()
                                + ", id ASC LIMIT ? OFFSET ?",
                        (row, index) ->
                                new Campaign(
                                        UUID.fromString(row.getString("id")),
                                        row.getString("name")),
                        page.text(),
                        page.pageSize(),
                        page.offset());
        return new PageResult<>(items, page.page(), page.pageSize(), total);
    }

    /** Đọc Campaign theo ID dùng chung với catalog. */
    @Override
    public Optional<Campaign> findCampaign(UUID id) {
        return jdbc
                .query(
                        "SELECT id, name FROM campaigns WHERE id = ?",
                        (row, index) ->
                                new Campaign(
                                        UUID.fromString(row.getString("id")),
                                        row.getString("name")),
                        id.toString())
                .stream()
                .findFirst();
    }

    /** Tạo Campaign để nhóm các Journey. */
    @Override
    public Campaign insertCampaign(Campaign campaign) {
        jdbc.update(
                "INSERT INTO campaigns (id, name) VALUES (?, ?)",
                campaign.id().toString(),
                campaign.name());
        return campaign;
    }

    /** Đổi tên Campaign hiện có. */
    @Override
    public Campaign renameCampaign(Campaign campaign) {
        jdbc.update(
                "UPDATE campaigns SET name = ? WHERE id = ?",
                campaign.name(),
                campaign.id().toString());
        return campaign;
    }
}
