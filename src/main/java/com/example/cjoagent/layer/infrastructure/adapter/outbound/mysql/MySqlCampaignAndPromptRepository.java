package com.example.cjoagent.layer.infrastructure.adapter.outbound.mysql;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.example.cjoagent.layer.application.port.outbound.CampaignAndPromptRepositoryPort;
import com.example.cjoagent.layer.domain.model.Campaign;
import com.example.cjoagent.layer.domain.model.PageQuery;
import com.example.cjoagent.layer.domain.model.PageResult;
import com.example.cjoagent.layer.domain.model.PromptVersion;
import com.example.cjoagent.layer.infrastructure.adapter.outbound.mysql.jpa.entity.PromptVersionEntity;
import com.example.cjoagent.layer.infrastructure.adapter.outbound.mysql.jpa.repository.CampaignJpaRepository;
import com.example.cjoagent.layer.infrastructure.adapter.outbound.mysql.jpa.repository.PromptVersionJpaRepository;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class MySqlCampaignAndPromptRepository implements CampaignAndPromptRepositoryPort {
    private final CampaignJpaRepository campaigns;
    private final PromptVersionJpaRepository prompts;
    private final JdbcTemplate jdbc;

    @Override
    public List<Campaign> findCampaigns() {
        return campaigns.findAllByOrderByNameAsc().stream()
                .map(row -> new Campaign(row.getId(), row.getName()))
                .toList();
    }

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

    /** Tạo Campaign với cùng bảng mà PoC đang sử dụng. */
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

    @Override
    public List<PromptVersion> findPromptVersions() {
        return prompts.findAllByOrderByIdDesc().stream().map(this::toPrompt).toList();
    }

    @Override
    public Optional<PromptVersion> findPromptVersion(long id) {
        return prompts.findById(id).map(this::toPrompt);
    }

    /** Đọc phiên bản prompt có khóa ghi để phối hợp với thao tác tạo bản nháp. */
    @Override
    public Optional<PromptVersion> lockPromptVersion(long id) {
        return prompts.findByIdForUpdate(id).map(this::toPrompt);
    }

    /** Kiểm tra có bản nháp tham chiếu tới prompt trước khi cho sửa hoặc xóa. */
    @Override
    public boolean promptVersionIsInUse(long id) {
        return Boolean.TRUE.equals(
                jdbc.queryForObject(
                        "SELECT EXISTS (SELECT 1 FROM activations WHERE prompt_version_id = ?)",
                        Boolean.class,
                        id));
    }

    @Override
    public PromptVersion createPromptVersion(String version, String content) {
        return toPrompt(prompts.saveAndFlush(new PromptVersionEntity(version, content)));
    }

    @Override
    public PromptVersion updatePromptContent(long id, String content) {
        var row = prompts.getReferenceById(id);
        row.updateContent(content);
        return toPrompt(row);
    }

    @Override
    public void deletePromptVersion(long id) {
        prompts.deleteById(id);
    }

    private PromptVersion toPrompt(PromptVersionEntity row) {
        return new PromptVersion(row.getId(), row.getVersion(), row.getContent());
    }
}
