package com.example.cjoagent.layer.application.service;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.example.cjoagent.layer.application.port.outbound.*;
import com.example.cjoagent.layer.domain.model.*;

import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class JourneySchedulerService {
    private final JourneyRuntimeRepositoryPort runtime;
    private final JourneyPublicationService publications;
    private final JourneySchedulePreviewService schedules;
    private final ProfileService profiles;
    private final ProfileIndex index;
    private final Clock clock;
    private final Duration catchUpWindow;

    public JourneySchedulerService(
            JourneyRuntimeRepositoryPort runtime,
            JourneyPublicationService publications,
            JourneySchedulePreviewService schedules,
            ProfileService profiles,
            ProfileIndex index,
            Clock clock,
            @Value("${cjo.runtime.catch-up-window:PT3H}") Duration catchUpWindow) {
        this.runtime = runtime;
        this.publications = publications;
        this.schedules = schedules;
        this.profiles = profiles;
        this.index = index;
        this.clock = clock;
        this.catchUpWindow = catchUpWindow;
    }

    /** Khôi phục cursor chưa tạo, đánh giá lịch đến hạn rồi thử các kỳ chưa chốt. */
    public void scan() {
        for (var id : runtime.uninitialized()) {
            var published = publications.published(id);
            var graph = published.graph();
            var first =
                    occurrences(graph, published.publishedAt()).stream().findFirst().orElse(null);
            runtime.initialize(
                    new JourneyRuntimeRepositoryPort.Publication(
                            id, published.publicationId(), published.publishedAt(), graph),
                    first);
        }
        var now = clock.instant();
        for (var cursor : runtime.due(now)) {
            schedule(cursor, now);
        }
        for (var run : runtime.ready(now)) {
            var current = clock.instant();
            var expires = run.scheduledAt().plus(catchUpWindow);
            var deadline = current.isAfter(expires) ? null : current.plusSeconds(60);
            runtime.begin(run, current, deadline).ifPresent(this::evaluate);
        }
    }

    private void schedule(JourneyRuntimeRepositoryPort.Cursor cursor, Instant now) {
        var graph = runtime.publication(cursor.publicationId()).graph();
        var expired = new ArrayList<Instant>();
        var eligible = new ArrayList<Instant>();
        var date = cursor.nextDueAt();
        Instant next = null;
        while (true) {
            var batch = occurrences(graph, date);
            if (batch.isEmpty()) {
                break;
            }
            for (var at : batch) {
                if (at.isAfter(now)) {
                    next = at;
                    break;
                }
                if (at.isBefore(now.minus(catchUpWindow))) {
                    expired.add(at);
                } else {
                    eligible.add(at);
                }
            }
            if (next != null || batch.size() < 50) {
                break;
            }
            date = batch.getLast().plus(1, ChronoUnit.MICROS);
        }
        var selected = eligible.isEmpty() ? null : eligible.removeLast();
        runtime.schedule(cursor, expired, eligible, selected, next);
    }

    private List<Instant> occurrences(JourneyGraph graph, Instant from) {
        return schedules
                .nextOccurrences(
                        starter(graph).configuration(),
                        graph.metadata().timeZone(),
                        from.minusNanos(500),
                        50)
                .stream()
                .map(
                        item ->
                                Instant.parse(item.utcIso())
                                        .plusNanos(500)
                                        .truncatedTo(ChronoUnit.MICROS))
                .distinct()
                .toList();
    }

    private void evaluate(JourneyRun run) {
        var graph = runtime.publication(run.publicationId()).graph();
        var fields =
                profiles.fields().stream()
                        .collect(Collectors.toMap(CdpField::id, Function.identity()));
        var filters =
                graph.metadata().segmentSnapshots().values().stream()
                        .map(
                                expression ->
                                        new ProfileIndex.Filter(
                                                expression.mode(),
                                                ProfileConditionValidator.encode(
                                                        expression, fields)))
                        .toList();
        try {
            index.scanAudience(filters, 500, ids -> runtime.stage(run, ids));
        } catch (ProfileIndex.Unavailable ex) {
            log.warn(
                    "Chưa chốt được kỳ {} lần đánh giá {}: {}",
                    run.id(),
                    run.evaluationNo(),
                    ex.getMessage());
            runtime.retry(run, clock.instant().plusSeconds(10));
            return;
        }
        runtime.finalizeEnrollment(run, starter(graph), clock.instant());
    }

    private static JourneyGraph.Node starter(JourneyGraph graph) {
        return graph.nodes().stream()
                .filter(
                        node ->
                                node.configuration() instanceof JourneyNodeConfig.Scheduled
                                        || node.configuration()
                                                instanceof JourneyNodeConfig.Recurring)
                .findFirst()
                .orElseThrow();
    }
}
