package com.example.cjoagent.layer.infrastructure.adapter.outbound.mysql;

import java.util.List;
import java.util.Optional;
import com.example.cjoagent.layer.infrastructure.adapter.outbound.mysql.jpa.entity.PromptVersionEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import com.example.cjoagent.layer.application.port.outbound.CampaignAndPromptRepositoryPort;
import com.example.cjoagent.layer.domain.model.Campaign;
import com.example.cjoagent.layer.domain.model.PromptVersion;
import com.example.cjoagent.layer.infrastructure.adapter.outbound.mysql.jpa.repository.CampaignJpaRepository;
import com.example.cjoagent.layer.infrastructure.adapter.outbound.mysql.jpa.repository.PromptVersionJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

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

    @Override
    public List<PromptVersion> findPromptVersions() {
        return prompts.findAllByOrderByIdDesc().stream()
                .map(this::toPrompt)
                .toList();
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
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM activations WHERE prompt_version_id = ?)", Boolean.class, id));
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
