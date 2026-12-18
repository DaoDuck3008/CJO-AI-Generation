package com.example.cjoagent.layer.application.service;

import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.cjoagent.layer.application.port.inbound.PromptVersionUseCase;
import com.example.cjoagent.layer.application.port.outbound.CampaignAndPromptRepositoryPort;
import com.example.cjoagent.layer.domain.model.PromptVersion;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PromptVersionService implements PromptVersionUseCase {
    private final CampaignAndPromptRepositoryPort repository;

    /** Đọc các phiên bản prompt theo thứ tự dùng trong danh mục. */
    @Override
    public List<PromptVersion> list() {
        return repository.findPromptVersions();
    }

    /** Đọc nội dung prompt theo ID hoặc báo không tìm thấy. */
    @Override
    public PromptVersion get(long id) {
        return repository.findPromptVersion(id).orElseThrow(() -> notFound(id));
    }

    /** Tạo phiên bản prompt và chuyển lỗi trùng khóa thành xung đột nghiệp vụ. */
    @Override
    public PromptVersion create(String version, String content) {
        try {
            return repository.createPromptVersion(version, content);
        } catch (DataIntegrityViolationException ex) {
            throw new PromptException(ErrorReason.CONFLICT, "Phiên bản prompt đã tồn tại.");
        }
    }

    /** Sửa nội dung prompt trong cùng giao dịch với việc khóa và kiểm tra tham chiếu. */
    @Override
    @Transactional
    public PromptVersion update(long id, String content) {
        lockUnusedPrompt(id);
        return repository.updatePromptContent(id, content);
    }

    /** Xóa phiên bản prompt sau khi xác nhận bản nháp chưa tham chiếu tới nó. */
    @Override
    @Transactional
    public void delete(long id) {
        lockUnusedPrompt(id);
        repository.deletePromptVersion(id);
    }

    /** Khóa prompt trước khi kiểm tra tham chiếu để tránh bản nháp bắt đầu dùng prompt giữa lúc sửa hoặc xóa. */
    private void lockUnusedPrompt(long id) {
        repository.lockPromptVersion(id).orElseThrow(() -> notFound(id));
        if (repository.promptVersionIsInUse(id)) {
            throw new PromptException(
                    ErrorReason.CONFLICT,
                    "Phiên bản prompt đã được draft sử dụng. Hãy tạo phiên bản mới.");
        }
    }

    private PromptException notFound(long id) {
        return new PromptException(
                ErrorReason.NOT_FOUND, "Không tìm thấy phiên bản prompt " + id + ".");
    }
}
