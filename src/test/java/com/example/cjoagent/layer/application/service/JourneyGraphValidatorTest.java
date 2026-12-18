package com.example.cjoagent.layer.application.service;

import static com.example.cjoagent.layer.domain.enum_constant.ActivationNodeType.*;
import static com.example.cjoagent.layer.domain.model.JourneyGraph.*;
import static java.time.Instant.parse;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.example.cjoagent.layer.application.port.outbound.ProfileImports;
import com.example.cjoagent.layer.domain.enum_constant.ActivationNodeType;
import com.example.cjoagent.layer.domain.model.CdpField;
import com.example.cjoagent.layer.domain.model.JourneyGraph;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation.Issue;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation.Mode;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation.Severity;
import com.example.cjoagent.layer.domain.model.JourneyNodeConfig;
import com.example.cjoagent.layer.domain.model.JourneyNodeConfig.CheckCondition;
import com.example.cjoagent.layer.domain.model.JourneyNodeConfig.CheckInteraction;
import com.example.cjoagent.layer.domain.model.JourneyNodeConfig.ConditionPath;
import com.example.cjoagent.layer.domain.model.JourneyNodeConfig.EventType;
import com.example.cjoagent.layer.domain.model.JourneyNodeConfig.Send;
import com.example.cjoagent.layer.domain.model.SegmentFilter;

class JourneyGraphValidatorTest {
    private final SegmentService segments = mock(SegmentService.class);
    private final ProfileService profiles = mock(ProfileService.class);
    private final ChannelResources channels = mock(ChannelResources.class);
    private final JourneyGraphValidator validator =
            new JourneyGraphValidator(segments, profiles, channels);

    private static final SegmentFilter EXPRESSION =
            new SegmentFilter(
                    SegmentFilter.Mode.ALL,
                    List.of(
                            new SegmentFilter.Condition(
                                    1, SegmentFilter.Operator.EQ, List.of("Hà Nội"))));

    @BeforeEach
    void setUp() {
        when(segments.get(1)).thenReturn(new SegmentService.Segment(1, "Khách mẫu", EXPRESSION));
        when(profiles.fields())
                .thenReturn(
                        List.of(new CdpField(1, "city", "Thành phố", CdpField.Type.TEXT, false)));
        var email = ChannelResources.Channel.EMAIL;
        var zns = ChannelResources.Channel.ZNS;
        when(channels.connection(11))
                .thenReturn(
                        new ChannelResources.Connection(
                                11, email, "demo-email", "Email demo", "demo", null, true, "DEMO"));
        when(channels.connection(12))
                .thenReturn(
                        new ChannelResources.Connection(
                                12, zns, "demo-zns", "ZNS demo", "demo", null, true, "DEMO"));
        when(channels.template(21, 2)).thenReturn(template(21, email, 11));
        when(channels.template(22, 2)).thenReturn(template(22, zns, 12));
    }

    @Test
    void validatesAllNodeTypesAndResolvesTheSecondEmailAcrossAWait() {
        var scheduled = scheduled();
        var emailA = email();
        var emailB = email();
        var wait = node(WAIT_DURATION, new JourneyNodeConfig.WaitDuration(2, "DAYS"));
        var check = interaction();
        var pathA = new ConditionPath(UUID.randomUUID(), "Bảo dưỡng", EXPRESSION);
        var pathB = new ConditionPath(UUID.randomUUID(), "Tư vấn", EXPRESSION);
        var condition = node(CHECK_CONDITION, new CheckCondition(List.of(pathA, pathB)));
        var zns = node(ZNS, new Send(12L, 22L, 2));
        var endWait =
                node(
                        WAIT_UNTIL_TIME,
                        new JourneyNodeConfig.WaitUntilTime(parse("2027-01-07T00:00:00Z")));

        var result =
                validator.validate(
                        graph(
                                List.of(
                                        scheduled, emailA, emailB, wait, check, condition, zns,
                                        endWait),
                                List.of(
                                        link(scheduled, NEXT, emailA),
                                        link(emailA, NEXT, emailB),
                                        link(emailB, NEXT, wait),
                                        link(wait, NEXT, check),
                                        link(check, TRUE, condition),
                                        end(check, FALSE),
                                        link(condition, pathA.id().toString(), zns),
                                        link(condition, pathB.id().toString(), endWait),
                                        end(condition, NOT_MATCHING))),
                        Mode.PUBLISH);

        assertThat(result.valid()).isTrue();
        assertThat(result.issues()).isEmpty();
        assertThat(result.interactionSources())
                .containsExactlyEntriesOf(Map.of(check.id(), emailB.id()));

        var recurring =
                node(
                        RECURRING,
                        new JourneyNodeConfig.Recurring(
                                List.of(
                                        new JourneyNodeConfig.Schedule(
                                                parse("2027-01-01T01:00:00Z"),
                                                JourneyNodeConfig.Frequency.DAILY),
                                        new JourneyNodeConfig.Schedule(
                                                parse("2027-01-01T01:00:00Z"),
                                                JourneyNodeConfig.Frequency.MONTHLY)),
                                parse("2027-02-01T01:00:00Z")));
        assertThat(validator.validate(graph(List.of(recurring), List.of()), Mode.PUBLISH).valid())
                .isTrue();
    }

    @Test
    void separatesIncompleteDraftsFromGraphsReadyForPublication() {
        var starter = scheduled();
        var check =
                node(
                        CHECK_CONDITION,
                        new CheckCondition(
                                List.of(
                                        new ConditionPath(
                                                UUID.randomUUID(), "Chưa đặt điều kiện", null))));
        var disconnected = email();
        var graph =
                graph(List.of(starter, check, disconnected), List.of(link(starter, NEXT, check)));

        var draft = validator.validate(graph, Mode.DRAFT);
        assertThat(draft.valid()).isTrue();
        assertThat(draft.issues()).allMatch(issue -> issue.severity() == Severity.WARNING);
        assertThat(draft.issues())
                .extracting(Issue::code)
                .contains(
                        "CONDITION_EXPRESSION_REQUIRED", "BRANCH_UNCONNECTED", "NODE_UNREACHABLE");
        assertThat(validator.validate(graph, Mode.PUBLISH).valid()).isFalse();
        verifyNoInteractions(profiles);
    }

    @Test
    void rejectsCyclesDuplicateStartersAndEdgesUsingDeletedPorts() {
        var starter = scheduled();
        var first = email();
        var second = email();
        var check =
                node(
                        CHECK_CONDITION,
                        new CheckCondition(
                                List.of(
                                        new ConditionPath(
                                                UUID.randomUUID(), "Tên nhánh", EXPRESSION))));
        var graph =
                graph(
                        List.of(starter, scheduled(), first, second, check),
                        List.of(
                                link(first, NEXT, second),
                                link(second, NEXT, first),
                                link(starter, NEXT, check),
                                end(check, UUID.randomUUID().toString())));
        assertThat(validator.validate(graph, Mode.DRAFT).issues())
                .extracting(Issue::code)
                .contains("GRAPH_CYCLE", "BRANCH_INVALID");

        assertThat(
                        validator
                                .validate(
                                        graph(List.of(starter, scheduled()), List.of()),
                                        Mode.PUBLISH)
                                .issues())
                .extracting(Issue::code)
                .contains("STARTER_DUPLICATE");
    }

    @Test
    void rejectsTooManyPathsAndReportsWrongConditionTypeAtTheBranch() {
        var starter = scheduled();
        var paths =
                IntStream.range(0, 11)
                        .mapToObj(
                                index ->
                                        new ConditionPath(
                                                UUID.randomUUID(), "Nhánh " + index, EXPRESSION))
                        .toList();
        var check = node(CHECK_CONDITION, new CheckCondition(paths));
        assertThat(
                        validator
                                .validate(
                                        graph(
                                                List.of(starter, check),
                                                List.of(link(starter, NEXT, check))),
                                        Mode.DRAFT)
                                .issues())
                .extracting(Issue::code)
                .contains("CONDITION_PATH_LIMIT");

        var expression =
                new SegmentFilter(
                        SegmentFilter.Mode.ALL,
                        List.of(
                                new SegmentFilter.Condition(
                                        1, SegmentFilter.Operator.GT, List.of("Hà Nội"))));
        var badPath = new ConditionPath(UUID.randomUUID(), "So sánh chữ", expression);
        var bad = node(CHECK_CONDITION, new CheckCondition(List.of(badPath)));
        assertThat(
                        validator
                                .validate(
                                        graph(
                                                List.of(starter, bad),
                                                List.of(link(starter, NEXT, bad))),
                                        Mode.DRAFT)
                                .issues())
                .anySatisfy(
                        issue -> {
                            assertThat(issue.code()).isEqualTo("CONDITION_EXPRESSION_INVALID");
                            assertThat(issue.nodeId()).isEqualTo(bad.id());
                            assertThat(issue.branchKey()).isEqualTo(badPath.id().toString());
                            assertThat(issue.path())
                                    .isEqualTo("configuration.paths.0.expression.conditions.0");
                        });
    }

    @Test
    void rejectsMissingAndAmbiguousInteractionSourcesOnDifferentPaths() {
        var starter = scheduled();
        var branch = new ConditionPath(UUID.randomUUID(), "Nhánh A", EXPRESSION);
        var split = node(CHECK_CONDITION, new CheckCondition(List.of(branch)));
        var emailA = email();
        var emailB = email();
        var check = interaction();
        var beforeMerge =
                List.of(
                        link(starter, NEXT, split),
                        link(split, branch.id().toString(), emailA),
                        link(emailA, NEXT, check),
                        end(check, TRUE),
                        end(check, FALSE));

        var edges = new ArrayList<>(beforeMerge);
        edges.add(link(split, NOT_MATCHING, check));
        var missing =
                validator.validate(
                        graph(List.of(starter, split, emailA, check), edges), Mode.PUBLISH);
        assertThat(missing.issues())
                .anyMatch(
                        issue ->
                                issue.nodeId().equals(check.id())
                                        && issue.code().equals("INTERACTION_SOURCE_REQUIRED"));
        assertThat(missing.interactionSources()).isEmpty();

        edges = new ArrayList<>(beforeMerge);
        edges.add(link(split, NOT_MATCHING, emailB));
        edges.add(link(emailB, NEXT, check));
        var ambiguous =
                validator.validate(
                        graph(List.of(starter, split, emailA, emailB, check), edges), Mode.PUBLISH);
        assertThat(ambiguous.issues())
                .anyMatch(
                        issue ->
                                issue.nodeId().equals(check.id())
                                        && issue.code().equals("INTERACTION_SOURCE_AMBIGUOUS"));
        assertThat(ambiguous.interactionSources()).isEmpty();
    }

    @Test
    void verifiesChannelAndExactVersionOfEachSendResource() {
        var starter = scheduled();
        var wrongChannel = node(EMAIL, new Send(12L, 22L, 2));
        var missingVersion = node(EMAIL, new Send(11L, 21L, 99));
        when(channels.template(21, 99)).thenThrow(new ProfileImports.Missing());
        var result =
                validator.validate(
                        graph(
                                List.of(starter, wrongChannel, missingVersion),
                                List.of(
                                        link(starter, NEXT, wrongChannel),
                                        link(wrongChannel, NEXT, missingVersion))),
                        Mode.PUBLISH);
        assertThat(result.issues())
                .extracting(Issue::code)
                .containsExactly(
                        "CONNECTOR_CHANNEL_MISMATCH",
                        "TEMPLATE_CHANNEL_MISMATCH",
                        "TEMPLATE_VERSION_NOT_FOUND");
    }

    private static ChannelResources.Template template(
            long id, ChannelResources.Channel channel, long connector) {
        return new ChannelResources.Template(
                id,
                channel,
                "demo",
                2,
                new ChannelResources.Content(
                        "Demo", connector, null, null, null, null, null, List.of()));
    }

    private static JourneyGraph graph(List<Node> nodes, List<Edge> edges) {
        return new JourneyGraph(
                new Metadata(DEFAULT_TIME_ZONE, List.of(1L), Map.of()), nodes, edges);
    }

    private static Node node(ActivationNodeType type, JourneyNodeConfig config) {
        return new Node(UUID.randomUUID(), type, type.name(), new Position(12, 20), config);
    }

    private static Node scheduled() {
        return node(SCHEDULED, new JourneyNodeConfig.Scheduled(parse("2027-01-01T01:00:00Z")));
    }

    private static Node email() {
        return node(EMAIL, new Send(11L, 21L, 2));
    }

    private static Node interaction() {
        return node(CHECK_INTERACTION, new CheckInteraction(EventType.EMAIL_CLICKED, null, null));
    }

    private static Edge link(Node from, String branch, Node to) {
        return new Edge(from.id(), branch, to.id(), false);
    }

    private static Edge end(Node from, String branch) {
        return new Edge(from.id(), branch, null, true);
    }
}
