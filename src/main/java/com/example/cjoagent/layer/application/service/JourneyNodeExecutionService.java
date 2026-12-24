package com.example.cjoagent.layer.application.service;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.example.cjoagent.layer.application.exception.JourneyRequestException;
import com.example.cjoagent.layer.application.port.outbound.*;
import com.example.cjoagent.layer.application.port.outbound.JourneySendRepositoryPort.*;
import com.example.cjoagent.layer.application.support.EmailTracking;
import com.example.cjoagent.layer.application.support.SendPayloads;
import com.example.cjoagent.layer.application.validation.ProfileConditionValidator;
import com.example.cjoagent.layer.domain.model.*;
import com.example.cjoagent.layer.domain.model.JourneyNodeConfig.*;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class JourneyNodeExecutionService {
    private static final int MAX_DETAIL = 500;

    private final JourneyRetryPolicy retry;
    private final SendPayloads payloads;
    private final EmailTracking tracking;
    private final JourneyRuntimeRepositoryPort runtime;
    private final JourneySendRepositoryPort sending;
    private final JourneyChannelSenderPort sender;
    private final ProfileService profiles;
    private final ProfileIndexPort index;
    private final ChannelResourceService channels;
    private final Clock clock;

    /** Điều phối một bước đã nhận, chỉ lưu kết quả nếu worker còn quyền. */
    public StepOutcome execute(NodeTask task, JourneyGraph graph) {
        var node =
                graph.nodes().stream()
                        .filter(item -> item.id().equals(task.nodeId()))
                        .findFirst()
                        .orElseThrow();
        var now = clock.instant();
        if (!runtime.lockClaim(task, now)) {
            return StepOutcome.LOST_CLAIM;
        }
        try {
            return switch (node.configuration()) {
                case Scheduled ignored ->
                        advance(task, graph, JourneyGraph.NEXT, "STARTER_COMPLETED", null);
                case Recurring ignored ->
                        advance(task, graph, JourneyGraph.NEXT, "STARTER_COMPLETED", null);
                case WaitDuration wait ->
                        wait(task, graph, now, duration(wait, now, graph.metadata().timeZone()));
                case WaitUntilTime wait -> wait(task, graph, now, wait.untilAt());
                case CheckCondition check -> condition(task, graph, check);
                case CheckInteraction check -> interaction(task, graph, check);
                case Send send -> send(task, graph, send);
            };
        } catch (ProfileIndexPort.Unavailable ex) {
            return retryOrFail(task, "PROFILE_READ_RETRIES_EXHAUSTED", null);
        } catch (ProfileImportRepositoryPort.Missing ex) {
            return fail(task, "PROFILE_NOT_FOUND");
        } catch (JourneyRequestException | ProfileValues.Invalid ex) {
            return fail(task, "NODE_CONFIGURATION_INVALID", ex.getMessage());
        } catch (IllegalArgumentException ex) {
            // Thông điệp của thư viện có thể kèm giá trị hồ sơ nên chỉ ghi loại lỗi.
            return fail(task, "NODE_CONFIGURATION_INVALID", ex.getClass().getSimpleName());
        }
    }

    /** Lỗi ngoài dự kiến theo cùng lịch thử lại, hết lượt thì chỉ kết thúc lượt của khách này. */
    public StepOutcome retryUnexpected(NodeTask task, RuntimeException cause) {
        return retryOrFail(task, "STEP_EXECUTION_FAILED", cause.getClass().getSimpleName());
    }

    private StepOutcome retryOrFail(NodeTask task, String reason, String detail) {
        if (task.failureCount() >= retry.delays().size()) {
            return fail(task, reason, detail);
        }
        var now = clock.instant();
        return deferred(
                runtime.defer(
                        task, now.plus(retry.delays().get(task.failureCount())), now, false, true),
                StepOutcome.RETRYING);
    }

    private static StepOutcome deferred(boolean saved, StepOutcome outcome) {
        return saved ? outcome : StepOutcome.LOST_CLAIM;
    }

    private StepOutcome wait(NodeTask task, JourneyGraph graph, Instant now, Instant until) {
        if (!task.bypassWait() && task.waitStartedAt() == null && until.isAfter(now)) {
            return deferred(runtime.defer(task, until, now, true, false), StepOutcome.WAITING);
        }
        return advance(
                task,
                graph,
                JourneyGraph.NEXT,
                task.bypassWait() ? "WAIT_BYPASSED" : "WAIT_COMPLETED",
                null);
    }

    private Instant duration(WaitDuration wait, Instant now, String zone) {
        var local = now.atZone(ZoneId.of(zone));
        return (switch (wait.unit()) {
                    case "MINUTES" -> local.plusMinutes(wait.amount());
                    case "HOURS" -> local.plusHours(wait.amount());
                    case "DAYS" -> local.plusDays(wait.amount());
                    case "WEEKS" -> local.plusWeeks(wait.amount());
                    case "MONTHS" -> local.plusMonths(wait.amount());
                    default -> throw new IllegalArgumentException("Đơn vị chờ không hợp lệ.");
                })
                .toInstant();
    }

    private StepOutcome condition(NodeTask task, JourneyGraph graph, CheckCondition check) {
        var profile =
                index.find(task.profileId()).orElseThrow(ProfileImportRepositoryPort.Missing::new);
        var fields =
                profiles.fields().stream()
                        .collect(Collectors.toMap(CdpField::id, Function.identity()));
        for (var path : check.paths()) {
            var expression = path.expression();
            var criteria = ProfileConditionValidator.encode(expression, fields);
            var matches =
                    criteria.stream()
                            .map(
                                    item ->
                                            matches(
                                                    item,
                                                    profile.attributes()
                                                            .get(Long.toString(item.fieldId()))));
            boolean matched =
                    expression.mode() == SegmentFilter.Mode.ALL
                            ? matches.allMatch(Boolean::booleanValue)
                            : matches.anyMatch(Boolean::booleanValue);
            if (matched) {
                return advance(task, graph, path.id().toString(), "CONDITION_MATCHED", null);
            }
        }
        return advance(task, graph, JourneyGraph.NOT_MATCHING, "NO_CONDITION_MATCH", null);
    }

    private boolean matches(SegmentFilter.EncodedCondition condition, Object value) {
        if (condition.operator() == SegmentFilter.Operator.EMPTY) {
            return value == null;
        }
        if (condition.operator() == SegmentFilter.Operator.NOT_EMPTY) {
            return value != null;
        }
        if (value == null) {
            return false;
        }
        var expected = condition.values();
        return switch (condition.operator()) {
            case EQ -> compare(value, expected.getFirst()) == 0;
            case NE -> compare(value, expected.getFirst()) != 0;
            case IN -> expected.stream().anyMatch(item -> compare(value, item) == 0);
            case GT -> compare(value, expected.getFirst()) > 0;
            case GTE -> compare(value, expected.getFirst()) >= 0;
            case LT -> compare(value, expected.getFirst()) < 0;
            case LTE -> compare(value, expected.getFirst()) <= 0;
            default -> throw new IllegalStateException("Toán tử rỗng đã được xử lý.");
        };
    }

    private int compare(Object left, Object right) {
        if (left instanceof Number && right instanceof Number) {
            return new BigDecimal(left.toString()).compareTo(new BigDecimal(right.toString()));
        }
        return left.toString().compareTo(right.toString());
    }

    private StepOutcome interaction(NodeTask task, JourneyGraph graph, CheckInteraction check) {
        var expected = check.sendStatus() == null ? null : check.sendStatus().name();
        var signal =
                sending.signal(task, check.sourceSendNodeId(), check.eventType().name(), expected);
        return advance(
                task,
                graph,
                signal.matched() ? JourneyGraph.TRUE : JourneyGraph.FALSE,
                signal.matched() ? "INTERACTION_MATCHED" : "INTERACTION_NOT_FOUND",
                signal.eventId());
    }

    private StepOutcome send(NodeTask task, JourneyGraph graph, Send config) {
        Prepared prepared = null;
        if (!sending.hasOperation(task.id())) {
            var template = channels.template(config.templateId(), config.templateVersion());
            var profile = profiles.get(task.profileId());
            var contact =
                    template.channel() == ChannelResourceService.Channel.EMAIL ? "email" : "phone";
            var recipient = Objects.toString(profile.attributes().get(contact), "").strip();
            if (recipient.isBlank() || recipient.length() > 255) {
                return fail(task, "RECIPIENT_MISSING");
            }
            var preview =
                    channels.renderForProfile(
                            new ChannelResourceService.TemplateInput(
                                    template.channel(), template.code(), template.content()),
                            profile);
            var issues =
                    preview.values().stream()
                            .filter(value -> value.issue() != null)
                            .map(
                                    value ->
                                            value.name()
                                                    + (ChannelResourceService.MISSING_VALUE.equals(
                                                                    value.issue())
                                                            ? ":MISSING"
                                                            : ":INVALID"))
                            .collect(Collectors.joining(","));
            if (!issues.isEmpty()) {
                return fail(task, "TEMPLATE_VARIABLE_INVALID", issues);
            }
            List<TrackingLink> links = List.of();
            if (template.channel() == ChannelResourceService.Channel.EMAIL && tracking.enabled()) {
                var tracked = tracking.apply(preview.body());
                preview =
                        new ChannelResourceService.Preview(
                                preview.title(), tracked.html(), preview.values());
                links = tracked.links();
            }
            prepared =
                    new Prepared(
                            config.connectorId(),
                            template.id(),
                            template.version(),
                            recipient,
                            payloads.encode(
                                    preview,
                                    template.content().providerTemplateCode(),
                                    channels.connection(config.connectorId())),
                            links);
        }
        var result = sending.reserve(task, prepared, clock.instant());
        if (result.action() == Action.SEND) {
            JourneyChannelSenderPort.Result response;
            try {
                response = sender.send(result.attemptId(), result.attemptNo(), result.message());
            } catch (RuntimeException ex) {
                response =
                        new JourneyChannelSenderPort.Result(
                                Outcome.UNKNOWN, null, "SEND_RESPONSE_UNAVAILABLE");
            }
            var responseAt = clock.instant();
            sending.record(result.attemptId(), response, responseAt);
            return switch (response.outcome()) {
                case ACCEPTED -> advance(task, graph, JourneyGraph.NEXT, "SEND_ACCEPTED", null);
                case FAILED -> fail(task, "SEND_FAILED", null, result.attemptId(), response.code());
                case UNKNOWN -> {
                    log.error(
                            "Send result unknown: journeyId={} runId={} taskId={}"
                                    + " attemptId={} code={}",
                            task.journeyId(),
                            task.runId(),
                            task.id(),
                            result.attemptId(),
                            response.code());
                    yield deferred(
                            runtime.defer(
                                    task,
                                    responseAt.plus(JourneySendRepositoryPort.UNCONFIRMED_RECHECK),
                                    responseAt,
                                    false,
                                    false),
                            StepOutcome.UNCONFIRMED);
                }
                case RETRY -> {
                    if (result.attemptNo() > retry.delays().size()) {
                        yield fail(task, "SEND_FAILED", null, result.attemptId(), response.code());
                    } else {
                        log.warn(
                                "Send failed temporarily, will retry: journeyId={} runId={}"
                                        + " taskId={} attemptId={} code={}",
                                task.journeyId(),
                                task.runId(),
                                task.id(),
                                result.attemptId(),
                                response.code());
                        yield deferred(
                                runtime.defer(
                                        task,
                                        responseAt.plus(retry.delays().get(result.attemptNo() - 1)),
                                        responseAt,
                                        false,
                                        false),
                                StepOutcome.RETRYING);
                    }
                }
            };
        }
        return switch (result.action()) {
            case COMPLETE -> advance(task, graph, JourneyGraph.NEXT, "SEND_ACCEPTED", null);
            case FAIL -> fail(task, "SEND_FAILED");
            case WAIT ->
                    deferred(
                            runtime.defer(task, result.wakeAt(), clock.instant(), false, false),
                            StepOutcome.UNCONFIRMED);
            case LOST_CLAIM -> StepOutcome.LOST_CLAIM;
            case SEND ->
                    throw new IllegalStateException(
                            "Không cấp hai lần gửi trong cùng bước thực thi.");
        };
    }

    private StepOutcome advance(
            NodeTask task, JourneyGraph graph, String branch, String reason, String eventId) {
        var edge =
                graph.edges().stream()
                        .filter(
                                item ->
                                        item.sourceNodeId().equals(task.nodeId())
                                                && branch.equals(item.branchKey()))
                        .findFirst()
                        .orElseGet(() -> lastStep(task, branch));
        var next =
                edge.terminal()
                        ? null
                        : graph.nodes().stream()
                                .filter(node -> node.id().equals(edge.targetNodeId()))
                                .findFirst()
                                .orElseThrow();
        return deferred(
                runtime.finish(
                        task, new NodeDecision(edge, next, reason, null, eventId), clock.instant()),
                StepOutcome.ADVANCED);
    }

    /** Node thường không có cạnh ra là bước cuối. Cổng CHECK luôn phải khai báo đích. */
    private JourneyGraph.Edge lastStep(NodeTask task, String branch) {
        if (!JourneyGraph.NEXT.equals(branch)) {
            throw new IllegalStateException("Nhánh " + branch + " chưa có đích.");
        }
        return new JourneyGraph.Edge(task.nodeId(), branch, null, true);
    }

    private StepOutcome fail(NodeTask task, String reason) {
        return fail(task, reason, null);
    }

    private StepOutcome fail(NodeTask task, String reason, String detail) {
        return fail(task, reason, detail, null, reason);
    }

    private StepOutcome fail(
            NodeTask task, String reason, String detail, UUID attemptId, String code) {
        var stored =
                detail == null || detail.length() <= MAX_DETAIL
                        ? detail
                        : detail.substring(0, MAX_DETAIL);
        if (!runtime.finish(
                task, new NodeDecision(null, null, reason, stored, null), clock.instant())) {
            return StepOutcome.LOST_CLAIM;
        }
        log.error(
                "Step failed: journeyId={} runId={} taskId={} attemptId={} reason={}"
                        + " detail={} code={}",
                task.journeyId(),
                task.runId(),
                task.id(),
                attemptId,
                reason,
                stored,
                code);
        return StepOutcome.FAILED;
    }
}
