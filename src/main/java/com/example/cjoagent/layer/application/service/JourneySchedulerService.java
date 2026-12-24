package com.example.cjoagent.layer.application.service;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.example.cjoagent.layer.application.port.outbound.*;
import com.example.cjoagent.layer.application.validation.ProfileConditionValidator;
import com.example.cjoagent.layer.domain.model.*;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class JourneySchedulerService {
    private enum ScanResult {
        IDLE,
        OPENED,
        RETRY_PENDING,
        SKIPPED
    }

    private final JourneyRuntimeRepositoryPort runtime;
    private final JourneyPublicationService publications;
    private final JourneySchedulePreviewService schedules;
    private final ProfileService profiles;
    private final ProfileIndexPort index;
    private final JourneyScanLockPort locks;
    private final Clock clock;
    private final Duration catchUp;

    public JourneySchedulerService(
            JourneyRuntimeRepositoryPort runtime,
            JourneyPublicationService publications,
            JourneySchedulePreviewService schedules,
            ProfileService profiles,
            ProfileIndexPort index,
            JourneyScanLockPort locks,
            Clock clock,
            @Value("${cjo.runtime.catch-up-window:PT3H}") Duration catchUp) {
        this.runtime = runtime;
        this.publications = publications;
        this.schedules = schedules;
        this.profiles = profiles;
        this.index = index;
        this.locks = locks;
        this.clock = clock;
        this.catchUp = catchUp;
    }

    /** Xét các mốc Starter trong cửa sổ chạy bù. ES chỉ cung cấp khách cho kỳ mới. */
    public void scan() {
        var now = clock.instant();
        var journeys = runtime.activeJourneys();
        var results = new EnumMap<ScanResult, Integer>(ScanResult.class);
        int failed = 0;
        for (var id : journeys) {
            try {
                results.merge(scan(id, now), 1, Integer::sum);
            } catch (RuntimeException ex) {
                failed++;
                log.error("Schedule scan failed: journeyId={}", id, ex);
            }
        }
        var durationMs = Duration.between(now, clock.instant()).toMillis();
        if (failed == 0 && results.getOrDefault(ScanResult.IDLE, 0) == journeys.size()) {
            log.info("Scan idle: activeJourneys={} durationMs={}", journeys.size(), durationMs);
            return;
        }
        log.info(
                "Scan finished: activeJourneys={} runsOpened={} retryPending={} skipped={}"
                        + " failed={} durationMs={}",
                journeys.size(),
                results.getOrDefault(ScanResult.OPENED, 0),
                results.getOrDefault(ScanResult.RETRY_PENDING, 0),
                results.getOrDefault(ScanResult.SKIPPED, 0),
                failed,
                durationMs);
    }

    /** Tạo lại bước kế bị thiếu của các Journey đang chạy. */
    public void recover() {
        for (var id : runtime.activeJourneys()) {
            try {
                int steps = runtime.recoverMissingSteps(id, clock.instant());
                if (steps > 0) {
                    log.warn("Missing steps recovered: journeyId={} steps={}", id, steps);
                }
            } catch (RuntimeException ex) {
                log.error("Step recovery failed: journeyId={}", id, ex);
            }
        }
    }

    private ScanResult scan(UUID journey, Instant now) {
        var published = publications.published(journey);
        var graph = published.graph();
        var starter =
                graph.nodes().stream()
                        .filter(
                                n ->
                                        n.configuration() instanceof JourneyNodeConfig.Scheduled
                                                || n.configuration()
                                                        instanceof JourneyNodeConfig.Recurring)
                        .findFirst()
                        .orElseThrow();
        var lower = now.minus(catchUp);
        runtime.closeExpired(journey, lower);
        var from = published.publishedAt().isAfter(lower) ? published.publishedAt() : lower;
        Instant selected = null;
        while (!from.isAfter(now)) {
            var batch =
                    schedules.nextOccurrences(
                            starter.configuration(),
                            graph.metadata().timeZone(),
                            from.minusNanos(500),
                            50);
            for (var item : batch) {
                var at = Instant.parse(item.utcIso()).plusNanos(500).truncatedTo(ChronoUnit.MICROS);
                if (at.isAfter(now)) {
                    break;
                }
                selected = at;
            }
            if (batch.size() < 50) {
                break;
            }
            from =
                    Instant.parse(batch.getLast().utcIso())
                            .plusNanos(500)
                            .truncatedTo(ChronoUnit.MICROS)
                            .plus(1, ChronoUnit.MICROS);
        }
        if (selected == null
                || !runtime.needsEvaluation(journey, published.publicationId(), selected)) {
            return ScanResult.IDLE;
        }
        return openLocked(journey, published, selected);
    }

    /** Chỉ một instance đọc ES cho kỳ này. Xét lại sau khi có khóa vì kỳ có thể vừa được mở. */
    private ScanResult openLocked(
            UUID journey, JourneyPublicationService.Published published, Instant selected) {
        var token = locks.tryLock(journey);
        if (token.isEmpty()) {
            log.debug("Run is being opened elsewhere: journeyId={}", journey);
            return ScanResult.SKIPPED;
        }
        try {
            if (!runtime.needsEvaluation(journey, published.publicationId(), selected)) {
                return ScanResult.SKIPPED;
            }
            return evaluate(journey, published, selected, clock.instant(), null);
        } finally {
            locks.unlock(journey, token.get());
        }
    }

    /** Chọn kỳ gần nhất đã đến hạn, hoặc kỳ kế tiếp còn mở được khi chạy sớm. */
    public Instant manualOccurrence(UUID journey, UUID publication, Instant now) {
        var published = publications.published(journey);
        if (!publication.equals(published.publicationId())) {
            return null;
        }
        var graph = published.graph();
        var starter =
                graph.nodes().stream()
                        .filter(
                                n ->
                                        n.configuration() instanceof JourneyNodeConfig.Scheduled
                                                || n.configuration()
                                                        instanceof JourneyNodeConfig.Recurring)
                        .findFirst()
                        .orElseThrow();
        var from = now.minus(catchUp);
        if (published.publishedAt().isAfter(from)) {
            from = published.publishedAt();
        }
        Instant due = null;
        // Chừa mốc tương lai đầu tiên chưa chạy, kể cả khi kỳ trước đã mở sớm.
        for (int batch = 0; batch < 10; batch++) {
            var occurrences =
                    schedules.nextOccurrences(
                            starter.configuration(),
                            graph.metadata().timeZone(),
                            from.minusNanos(500),
                            50);
            for (var item : occurrences) {
                var at = Instant.parse(item.utcIso()).plusNanos(500).truncatedTo(ChronoUnit.MICROS);
                if (runtime.needsEvaluation(journey, publication, at)) {
                    if (at.isAfter(now)) {
                        return due == null ? at : due;
                    }
                    due = at;
                }
            }
            if (occurrences.size() < 50) {
                break;
            }
            from =
                    Instant.parse(occurrences.getLast().utcIso())
                            .plusNanos(500)
                            .truncatedTo(ChronoUnit.MICROS)
                            .plus(1, ChronoUnit.MICROS);
        }
        return due;
    }

    public boolean canOpen(UUID journey, UUID publication, Instant at) {
        return runtime.needsEvaluation(journey, publication, at);
    }

    /** Mở đúng mốc đã được chấp nhận, dùng chung đường ghi danh với scheduler định kỳ. */
    public UUID openManual(UUID journey, UUID publication, Instant at, UUID execution) {
        var published = publications.published(journey);
        if (!publication.equals(published.publicationId())) {
            throw new IllegalStateException("Cấu hình Journey đã thay đổi.");
        }
        evaluate(journey, published, at, clock.instant(), execution);
        return runtime.finalizedRun(journey, publication, at).orElseThrow();
    }

    private ScanResult evaluate(
            UUID journey,
            JourneyPublicationService.Published published,
            Instant selected,
            Instant now,
            UUID execution) {
        log.info("Opening run: journeyId={} scheduledAt={}", journey, selected);
        var graph = published.graph();
        var fields =
                profiles.fields().stream()
                        .collect(Collectors.toMap(CdpField::id, Function.identity()));
        var filters =
                graph.metadata().segmentSnapshots().values().stream()
                        .map(
                                e ->
                                        new ProfileIndexPort.Filter(
                                                e.mode(),
                                                ProfileConditionValidator.encode(e, fields)))
                        .toList();
        var matches = new LinkedHashSet<String>();
        try {
            index.scanAudience(filters, 500, matches::addAll);
        } catch (ProfileIndexPort.Unavailable ex) {
            runtime.recordRun(
                    journey,
                    published.publicationId(),
                    selected,
                    graph,
                    List.of(),
                    "ES_UNAVAILABLE",
                    now,
                    execution);
            if (execution != null) {
                throw ex;
            }
            log.warn(
                    "Audience not fully read, will retry: journeyId={} scheduledAt={}",
                    journey,
                    selected);
            return ScanResult.RETRY_PENDING;
        }
        var opened =
                runtime.recordRun(
                        journey,
                        published.publicationId(),
                        selected,
                        graph,
                        List.copyOf(matches),
                        null,
                        now,
                        execution);
        if (opened.isEmpty()) {
            return ScanResult.SKIPPED;
        }
        var run = opened.get();
        log.info(
                "Run opened: journeyId={} runId={} scheduledAt={} matched={} enrolled={}"
                        + " skipped={}",
                journey,
                run.id(),
                selected,
                run.matched(),
                run.matched() - run.skipped(),
                run.skipped());
        return ScanResult.OPENED;
    }
}
