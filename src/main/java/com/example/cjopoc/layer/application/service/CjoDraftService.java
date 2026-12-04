package com.example.cjopoc.layer.application.service;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import com.example.cjopoc.layer.application.port.inbound.CjoDraftUseCase;
import com.example.cjopoc.layer.application.port.outbound.CjoDraftRepositoryPort;
import com.example.cjopoc.layer.application.port.outbound.CjoGenerationPort;
import com.example.cjopoc.layer.application.port.outbound.CjoGenerationPort.GenerationException;
import com.example.cjopoc.layer.application.port.outbound.CjoGenerationPort.Result;
import com.example.cjopoc.layer.application.port.outbound.DemoResourcesPort;
import com.example.cjopoc.layer.application.port.outbound.DemoSeedRepositoryPort;
import com.example.cjopoc.layer.domain.model.CjoDraft;
import com.example.cjopoc.layer.domain.model.CjoDraft.Outcome;
import com.example.cjopoc.layer.domain.model.CjoDraft.Preview;
import com.example.cjopoc.layer.domain.model.CjoDraft.Status;
import com.example.cjopoc.layer.domain.model.DemoResources;
import com.example.cjopoc.layer.domain.model.PromptVersion;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class CjoDraftService implements CjoDraftUseCase {
    private final CjoDraftRepositoryPort drafts;
    private final DemoSeedRepositoryPort seed;
    private final DemoResourcesPort resources;
    private final CjoGenerationPort generator;
    private final CjoPreviewMapper mapper;
    private final ExecutorService cjoExecutor;

    @Override
    public Submission submit(String description, UUID campaignId, Long promptVersionId, List<UUID> segmentIds) {
        var campaign = seed.findCampaigns().stream()
                .filter(entry -> campaignId == null || entry.id().equals(campaignId))
                .findFirst()
                .orElseThrow(() -> new DraftException(ErrorReason.INVALID_INPUT, "Không tìm thấy campaign."));
        var prompt = seed.findPromptVersions().stream()
                .filter(entry -> promptVersionId == null || entry.id() == promptVersionId)
                .findFirst()
                .orElseThrow(() -> new DraftException(ErrorReason.INVALID_INPUT, "Không tìm thấy phiên bản prompt."));
        var catalog = resolveGenerationResources(segmentIds);
        UUID id = UUID.randomUUID();

        var draft = new CjoDraft(id, campaign.id(), prompt.id(), description.strip(), Status.PENDING, null, null);
        var pinnedPrompt = drafts.create(draft)
                .orElseThrow(() -> new DraftException(ErrorReason.INVALID_INPUT, "Không tìm thấy phiên bản prompt."));

        try {
            cjoExecutor.submit(() -> generate(draft, pinnedPrompt, catalog));
            return new Submission(id, true);
        } catch (RejectedExecutionException ex) {
            drafts.transition(id, Status.PENDING, Status.FAILED, null, "Hàng đợi đang đầy hoặc worker đã dừng.");
            return new Submission(id, false);
        }
    }

    private DemoResources resolveGenerationResources(List<UUID> segmentIds) {
        if (segmentIds == null) {
            var catalog = resources.read();
            if (catalog.segments().size() == 1) {
                return catalog;
            }
            throw new DraftException(ErrorReason.INVALID_INPUT, "Hãy cung cấp segmentIds cho bản nháp.");
        }

        var selectedIds = Set.copyOf(segmentIds);
        var catalog = resources.readForSegments(selectedIds);
        var resolvedIds = catalog.segments().values().stream()
                .map(DemoResources.Resource::id).collect(Collectors.toSet());
        if (!resolvedIds.equals(selectedIds)) {
            throw new DraftException(ErrorReason.INVALID_INPUT, "Có segmentId không khả dụng trong danh mục.");
        }
        return catalog;
    }

    private void generate(CjoDraft draft, PromptVersion prompt, DemoResources catalog) {
        UUID id = draft.id();
        if (!drafts.transition(id, Status.PENDING, Status.RUNNING, null, null)) {
            return;
        }
        Result result = null;
        try {
            result = generator.generate(draft.description(), prompt, catalog);
            var preview = mapper.map(draft, result, catalog);
            var status = switch (preview.modelStatus()) {
                case GENERATED -> Status.READY_FOR_REVIEW;
                case NEEDS_INPUT -> Status.NEEDS_INPUT;
                case UNSUPPORTED -> Status.UNSUPPORTED;
            };
            drafts.transition(id, Status.RUNNING, status, preview, null);
        } catch (IllegalArgumentException ex) {
            var usage = ex instanceof GenerationException generationError
                    ? generationError.usage()
                    : result == null ? null : result.usage();
            var rejected = usage == null ? null
                    : new Preview(result == null ? null : result.status(), null, null, List.of(), ex.getMessage(), usage);
            drafts.transition(id, Status.RUNNING, Status.FAILED, rejected, ex.getMessage());
        } catch (RuntimeException ex) {
            log.error("CJO generation failed for {}", id, ex);
            drafts.transition(id, Status.RUNNING, Status.FAILED, null, "Worker không thể hoàn thành yêu cầu.");
        }
    }

    @Override
    public CjoDraft get(UUID id) {
        return drafts.find(id).orElseThrow(() -> notFound(id));
    }

    @Override
    @Transactional
    public CjoDraft confirm(UUID id) {
        var draft = drafts.lockForConfirmation(id).orElseThrow(() -> notFound(id));
        if (draft.status() == Status.CONFIRMED) {
            return draft;
        }
        var preview = draft.preview();
        if (draft.status() != Status.READY_FOR_REVIEW || preview == null
                || preview.modelStatus() != Outcome.GENERATED) {
            throw new DraftException(ErrorReason.NOT_CONFIRMABLE, "Bản nháp chưa có kết quả hợp lệ để xác nhận.");
        }
        var references = new HashSet<UUID>();
        int roots = 0;
        for (var node : preview.nodeRequests()) {
            UUID parent = node.body().previousId();
            if (parent == null) {
                roots++;
            }
            if (!id.equals(node.body().activationId()) || (parent != null && !references.contains(parent))
                    || node.referenceId() == null || !references.add(node.referenceId())) {
                throw new DraftException(ErrorReason.NOT_CONFIRMABLE, "Tham chiếu node trong bản nháp không hợp lệ.");
            }
        }
        if (roots != 1) {
            throw new DraftException(ErrorReason.NOT_CONFIRMABLE, "Bản nháp cần đúng một node gốc.");
        }
        drafts.insertNodes(preview);
        if (!drafts.transition(id, Status.READY_FOR_REVIEW, Status.CONFIRMED, preview, null)) {
            throw new DraftException(ErrorReason.NOT_CONFIRMABLE, "Trạng thái bản nháp đã thay đổi.");
        }
        return get(id);
    }

    private DraftException notFound(UUID id) {
        return new DraftException(ErrorReason.NOT_FOUND, "Không tìm thấy bản nháp " + id + ".");
    }
}
