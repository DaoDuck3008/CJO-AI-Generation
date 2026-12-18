package com.example.cjoagent.layer.application.service;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.cjoagent.layer.application.port.inbound.CjoDraftUseCase;
import com.example.cjoagent.layer.application.port.outbound.CampaignAndPromptRepositoryPort;
import com.example.cjoagent.layer.application.port.outbound.CjoDraftRepositoryPort;
import com.example.cjoagent.layer.application.port.outbound.CjoGenerationPort;
import com.example.cjoagent.layer.application.port.outbound.CjoGenerationPort.GenerationException;
import com.example.cjoagent.layer.application.port.outbound.CjoGenerationPort.Result;
import com.example.cjoagent.layer.application.port.outbound.JourneyResourceCatalogPort;
import com.example.cjoagent.layer.domain.model.CjoDraft;
import com.example.cjoagent.layer.domain.model.CjoDraft.Outcome;
import com.example.cjoagent.layer.domain.model.CjoDraft.Preview;
import com.example.cjoagent.layer.domain.model.CjoDraft.Status;
import com.example.cjoagent.layer.domain.model.JourneyResourceCatalog;
import com.example.cjoagent.layer.domain.model.PromptVersion;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class CjoDraftService implements CjoDraftUseCase {
    private final CjoDraftRepositoryPort drafts;
    private final CampaignAndPromptRepositoryPort campaignsAndPrompts;
    private final JourneyResourceCatalogPort resources;
    private final CjoGenerationPort generator;
    private final CjoPreviewMapper mapper;
    private final ExecutorService cjoExecutor;

    /** Kiểm tra tài nguyên, lưu bản nháp và giữ phiên bản prompt trước khi giao việc sinh cho worker. */
    @Override
    public Submission submit(
            String description, UUID campaignId, Long promptVersionId, List<String> segmentIds) {
        var catalog = resolveGenerationResources(segmentIds);
        var campaign =
                campaignsAndPrompts.findCampaigns().stream()
                        .filter(entry -> campaignId == null || entry.id().equals(campaignId))
                        .findFirst()
                        .orElseThrow(
                                () ->
                                        new DraftException(
                                                ErrorReason.INVALID_INPUT,
                                                "Không tìm thấy campaign."));
        var prompt =
                campaignsAndPrompts.findPromptVersions().stream()
                        .filter(entry -> promptVersionId == null || entry.id() == promptVersionId)
                        .findFirst()
                        .orElseThrow(
                                () ->
                                        new DraftException(
                                                ErrorReason.INVALID_INPUT,
                                                "Không tìm thấy phiên bản prompt."));
        UUID id = UUID.randomUUID();

        var draft =
                new CjoDraft(
                        id,
                        campaign.id(),
                        prompt.id(),
                        description.strip(),
                        Status.PENDING,
                        null,
                        null);
        var pinnedPrompt =
                drafts.create(draft)
                        .orElseThrow(
                                () ->
                                        new DraftException(
                                                ErrorReason.INVALID_INPUT,
                                                "Không tìm thấy phiên bản prompt."));

        log.info(
                "CJO draft persisted draftId={} status={} campaignId={} promptVersionId={}"
                        + " segmentCount={}",
                id,
                Status.PENDING,
                draft.campaignId(),
                pinnedPrompt.id(),
                catalog.segments().size());
        long submittedAt = System.nanoTime();
        try {
            cjoExecutor.submit(() -> generate(draft, pinnedPrompt, catalog, submittedAt));
            log.info("CJO draft queued draftId={}", id);
            return new Submission(id, true);
        } catch (RejectedExecutionException ex) {
            drafts.transition(
                    id,
                    Status.PENDING,
                    Status.FAILED,
                    null,
                    "Hàng đợi đang đầy hoặc worker đã dừng.");
            log.warn("CJO draft queue rejected draftId={}", id);
            return new Submission(id, false);
        }
    }

    /** Chỉ đưa Segment đã chọn vào catalog sinh và báo lỗi nếu một ID vắng trong danh mục. */
    private JourneyResourceCatalog resolveGenerationResources(List<String> segmentIds) {
        if (segmentIds == null || segmentIds.isEmpty()) {
            throw new DraftException(
                    ErrorReason.INVALID_INPUT, "Hãy cung cấp ít nhất một ID trong segmentIds.");
        }

        Set<Long> selectedIds;
        try {
            selectedIds = segmentIds.stream().map(Long::parseLong).collect(Collectors.toSet());
        } catch (NumberFormatException ex) {
            throw new DraftException(
                    ErrorReason.INVALID_INPUT, "segmentIds cần chứa ID số hợp lệ từ danh mục.");
        }
        var catalog = resources.readForSegments(selectedIds);
        var resolvedIds =
                catalog.segments().values().stream()
                        .map(JourneyResourceCatalog.Resource::id)
                        .collect(Collectors.toSet());
        if (!resolvedIds.equals(selectedIds)) {
            throw new DraftException(
                    ErrorReason.INVALID_INPUT, "Có segmentId không khả dụng trong danh mục.");
        }
        return catalog;
    }

    /** Chuyển bản nháp sang RUNNING, gọi bộ sinh rồi lưu kết quả đã kiểm tra hoặc lý do thất bại. */
    private void generate(
            CjoDraft draft,
            PromptVersion prompt,
            JourneyResourceCatalog catalog,
            long submittedAt) {
        UUID id = draft.id();
        long startedAt = System.nanoTime();
        if (!drafts.transition(id, Status.PENDING, Status.RUNNING, null, null)) {
            log.warn("CJO generation skipped draftId={} expectedStatus={}", id, Status.PENDING);
            return;
        }
        log.info(
                "CJO generation started draftId={} status={} queueMs={}",
                id,
                Status.RUNNING,
                TimeUnit.NANOSECONDS.toMillis(startedAt - submittedAt));
        Result result = null;
        try {
            result = generator.generate(draft.description(), prompt, catalog);
            var preview =
                    mapper.map(
                            draft,
                            result,
                            catalog,
                            CjoNodeCatalog.supportsExtendedJourney(prompt.version()));
            var status =
                    switch (preview.modelStatus()) {
                        case GENERATED -> Status.READY_FOR_REVIEW;
                        case NEEDS_INPUT -> Status.NEEDS_INPUT;
                        case UNSUPPORTED -> Status.UNSUPPORTED;
                    };
            if (drafts.transition(id, Status.RUNNING, status, preview, null)) {
                var usage = preview.usage();
                log.info(
                        "CJO generation finished draftId={} status={} nodeCount={} totalTokens={}"
                                + " durationMs={}",
                        id,
                        status,
                        preview.nodeRequests().size(),
                        usage == null ? null : usage.totalTokens(),
                        elapsedMillis(startedAt));
            } else {
                log.warn(
                        "CJO generation result skipped draftId={} expectedStatus={}"
                                + " generatedStatus={}",
                        id,
                        Status.RUNNING,
                        status);
            }
        } catch (IllegalArgumentException ex) {
            var usage =
                    ex instanceof GenerationException generationError
                            ? generationError.usage()
                            : result == null ? null : result.usage();
            var rejected =
                    usage == null
                            ? null
                            : new Preview(
                                    result == null ? null : result.status(),
                                    null,
                                    null,
                                    List.of(),
                                    ex.getMessage(),
                                    usage);
            log.warn(
                    "CJO generation rejected draftId={} stage={} totalTokens={} durationMs={}",
                    id,
                    result == null ? "provider" : "validation",
                    usage == null ? null : usage.totalTokens(),
                    elapsedMillis(startedAt));
            drafts.transition(id, Status.RUNNING, Status.FAILED, rejected, ex.getMessage());
        } catch (RuntimeException ex) {
            log.error(
                    "CJO generation aborted draftId={} errorType={} durationMs={}",
                    id,
                    ex.getClass().getSimpleName(),
                    elapsedMillis(startedAt),
                    ex);
            drafts.transition(
                    id,
                    Status.RUNNING,
                    Status.FAILED,
                    null,
                    "Worker không thể hoàn thành yêu cầu.");
        }
    }

    private long elapsedMillis(long startedAt) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
    }

    /** Đọc bản nháp theo UUID, kể cả bản đã xác nhận. */
    @Override
    public CjoDraft get(UUID id) {
        return drafts.find(id).orElseThrow(() -> notFound(id));
    }

    /**
     * Khóa bản nháp trong giao dịch trước khi kiểm tra quan hệ cha con và chèn các node.
     * Nếu đã CONFIRMED, trả bản hiện có để xác nhận lặp không tạo node trùng.
     */
    @Override
    @Transactional
    public CjoDraft confirm(UUID id) {
        var draft = drafts.lockForConfirmation(id).orElseThrow(() -> notFound(id));
        if (draft.status() == Status.CONFIRMED) {
            return draft;
        }
        var preview = draft.preview();
        if (draft.status() != Status.READY_FOR_REVIEW
                || preview == null
                || preview.modelStatus() != Outcome.GENERATED) {
            throw new DraftException(
                    ErrorReason.NOT_CONFIRMABLE, "Bản nháp chưa có kết quả hợp lệ để xác nhận.");
        }
        var references = new HashSet<UUID>();
        int roots = 0;
        for (var node : preview.nodeRequests()) {
            UUID parent = node.body().previousId();
            if (parent == null) {
                roots++;
            }
            if (!id.equals(node.body().activationId())
                    || (parent != null && !references.contains(parent))
                    || node.referenceId() == null
                    || !references.add(node.referenceId())) {
                throw new DraftException(
                        ErrorReason.NOT_CONFIRMABLE,
                        "Tham chiếu node trong bản nháp không hợp lệ.");
            }
        }
        if (roots != 1) {
            throw new DraftException(
                    ErrorReason.NOT_CONFIRMABLE, "Bản nháp cần đúng một node gốc.");
        }
        drafts.insertNodes(preview);
        if (!drafts.transition(id, Status.READY_FOR_REVIEW, Status.CONFIRMED, preview, null)) {
            throw new DraftException(
                    ErrorReason.NOT_CONFIRMABLE, "Trạng thái bản nháp đã thay đổi.");
        }
        return get(id);
    }

    private DraftException notFound(UUID id) {
        return new DraftException(ErrorReason.NOT_FOUND, "Không tìm thấy bản nháp " + id + ".");
    }
}
