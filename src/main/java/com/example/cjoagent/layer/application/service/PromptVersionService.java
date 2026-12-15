package com.example.cjoagent.layer.application.service;

import java.util.List;
import com.example.cjoagent.layer.application.port.inbound.PromptVersionUseCase;
import com.example.cjoagent.layer.application.port.outbound.CampaignAndPromptRepositoryPort;
import com.example.cjoagent.layer.domain.model.PromptVersion;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PromptVersionService implements PromptVersionUseCase {
    private final CampaignAndPromptRepositoryPort repository;

    @Override
    public List<PromptVersion> list() {
        return repository.findPromptVersions();
    }

    @Override
    public PromptVersion get(long id) {
        return repository.findPromptVersion(id).orElseThrow(() -> notFound(id));
    }

    @Override
    public PromptVersion create(String version, String content) {
        try {
            return repository.createPromptVersion(version, content);
        } catch (DataIntegrityViolationException ex) {
            throw new PromptException(ErrorReason.CONFLICT, "Phiên bản prompt đã tồn tại.");
        }
    }

    @Override
    @Transactional
    public PromptVersion update(long id, String content) {
        lockUnusedPrompt(id);
        return repository.updatePromptContent(id, content);
    }

    @Override
    @Transactional
    public void delete(long id) {
        lockUnusedPrompt(id);
        repository.deletePromptVersion(id);
    }

    private void lockUnusedPrompt(long id) {
        repository.lockPromptVersion(id).orElseThrow(() -> notFound(id));
        if (repository.promptVersionIsInUse(id)) {
            throw new PromptException(ErrorReason.CONFLICT,
                    "Phiên bản prompt đã được draft sử dụng. Hãy tạo phiên bản mới.");
        }
    }

    private PromptException notFound(long id) {
        return new PromptException(ErrorReason.NOT_FOUND, "Không tìm thấy phiên bản prompt " + id + ".");
    }
}
