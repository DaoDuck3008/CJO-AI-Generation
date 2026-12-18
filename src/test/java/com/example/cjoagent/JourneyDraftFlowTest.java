package com.example.cjoagent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.example.cjoagent.layer.application.port.outbound.CampaignAndPromptRepositoryPort;
import com.example.cjoagent.layer.application.port.outbound.CjoDraftRepositoryPort;
import com.example.cjoagent.layer.application.port.outbound.CjoGenerationPort.Node;
import com.example.cjoagent.layer.application.port.outbound.CjoGenerationPort.Result;
import com.example.cjoagent.layer.application.service.CjoDraftService;
import com.example.cjoagent.layer.application.service.CjoPreviewMapper;
import com.example.cjoagent.layer.application.service.ReadJourneyCatalogService;
import com.example.cjoagent.layer.domain.enum_constant.ActivationNodeType;
import com.example.cjoagent.layer.domain.model.Campaign;
import com.example.cjoagent.layer.domain.model.CdpField;
import com.example.cjoagent.layer.domain.model.CjoDraft;
import com.example.cjoagent.layer.domain.model.CjoDraft.Outcome;
import com.example.cjoagent.layer.domain.model.CjoDraft.Preview;
import com.example.cjoagent.layer.domain.model.CjoDraft.Status;
import com.example.cjoagent.layer.domain.model.JourneyResourceCatalog;
import com.example.cjoagent.layer.domain.model.JourneyResourceCatalog.Channel;
import com.example.cjoagent.layer.domain.model.JourneyResourceCatalog.Connection;
import com.example.cjoagent.layer.domain.model.JourneyResourceCatalog.Resource;
import com.example.cjoagent.layer.domain.model.JourneyResourceCatalog.SendTemplate;
import com.example.cjoagent.layer.domain.model.JourneyResourceCatalog.TemplateVariable;
import com.example.cjoagent.layer.domain.model.PromptVersion;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller.CjoDraftController;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller.JourneyCatalogController;
import com.fasterxml.jackson.databind.ObjectMapper;

class JourneyDraftFlowTest {
    private static final String SEGMENT = "segment_1";
    private static final String TEMPLATE = "demo-maintenance";
    private final ObjectMapper json = new ObjectMapper();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final AtomicReference<CjoDraft> storedDraft = new AtomicReference<>();
    private final AtomicReference<Result> aiResult = new AtomicReference<>();
    private final CjoDraftRepositoryPort drafts = mock(CjoDraftRepositoryPort.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() throws Exception {
        var field = new CdpField(1, "full_name", "Họ tên", CdpField.Type.TEXT, true);
        var template =
                new SendTemplate(2, "Nhắc lịch bảo dưỡng", "Lịch hẹn", 8, 2, null, List.of());
        var zns =
                new SendTemplate(
                        3,
                        "Nhắc lịch ZNS",
                        "Lịch hẹn",
                        9,
                        1,
                        "demo-101",
                        List.of(
                                new TemplateVariable(
                                        "person", 1, "full_name", CdpField.Type.TEXT, true)));
        var catalog =
                new JourneyResourceCatalog(
                        UUID.randomUUID(),
                        Map.of(
                                SEGMENT,
                                new Resource(1, "Bảo dưỡng"),
                                "segment_5",
                                new Resource(5, "Ngoài phạm vi")),
                        Map.of(TEMPLATE, template),
                        Map.of("zns-only", zns),
                        Map.of(field.code(), field),
                        Map.of(
                                8L,
                                new Connection(
                                        8, Channel.EMAIL, "mail", "Email demo", "Demo", "DEMO"),
                                9L,
                                new Connection(
                                        9, Channel.ZNS, "zalo", "ZNS demo", "Demo", "DEMO")));
        var prompt = new PromptVersion(5L, "v5", "Generate a journey draft");
        var resources = mock(CampaignAndPromptRepositoryPort.class);
        when(resources.findCampaigns())
                .thenReturn(List.of(new Campaign(UUID.randomUUID(), "Tuyển sinh")));
        when(resources.findPromptVersions()).thenReturn(List.of(prompt));
        when(drafts.create(any()))
                .thenAnswer(
                        call -> {
                            storedDraft.set(call.getArgument(0));
                            return Optional.of(prompt);
                        });
        when(drafts.find(any())).thenAnswer(call -> findDraft(call.getArgument(0)));
        when(drafts.lockForConfirmation(any())).thenAnswer(call -> findDraft(call.getArgument(0)));
        when(drafts.transition(
                        any(), any(), any(), nullable(Preview.class), nullable(String.class)))
                .thenAnswer(
                        call ->
                                updateDraft(
                                        call.getArgument(0),
                                        call.getArgument(1),
                                        call.getArgument(2),
                                        call.getArgument(3),
                                        call.getArgument(4)));
        var service =
                new CjoDraftService(
                        drafts,
                        resources,
                        () -> catalog,
                        (description, version, selectedResources) -> {
                            assertThat(selectedResources.segments()).containsOnlyKeys(SEGMENT);
                            return aiResult.get();
                        },
                        new CjoPreviewMapper(),
                        worker);
        mvc =
                MockMvcBuilders.standaloneSetup(
                                new CjoDraftController(service),
                                new JourneyCatalogController(
                                        new ReadJourneyCatalogService(resources, () -> catalog)))
                        .setControllerAdvice(
                                new com.example.cjoagent.layer.infrastructure.adapter.inbound.web
                                        .controller.ApiExceptionHandler())
                        .build();
    }

    @AfterEach
    void stopWorker() {
        worker.shutdownNow();
    }

    @Test
    void mapsCatalogResourcesAndConfirmsDraftOnlyOnce() throws Exception {
        mvc.perform(get("/api/v1/journey-catalog"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resources.segments." + SEGMENT + ".id").value(1))
                .andExpect(jsonPath("$.promptVersions[0].version").value("v5"));

        var start =
                new Node(
                        "start",
                        null,
                        null,
                        ActivationNodeType.SCHEDULED,
                        "Bắt đầu",
                        null,
                        json.readTree(
                                """
                                {"scheduled":{"startAt":"2027-01-15T01:00:00Z"}}
                                """));
        var email =
                new Node(
                        "email",
                        "start",
                        null,
                        ActivationNodeType.EMAIL,
                        "Giới thiệu CNTT",
                        TEMPLATE,
                        null);
        aiResult.set(
                new Result(
                        Outcome.GENERATED,
                        "Tuyển sinh",
                        SEGMENT,
                        List.of(start, email),
                        List.of()));

        var path = submitDraft();
        mvc.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY_FOR_REVIEW"))
                .andExpect(
                        jsonPath("$.preview.nodeRequests[1].body.configuration.email.templateId")
                                .value(2))
                .andExpect(
                        jsonPath(
                                        "$.preview.nodeRequests[1].body.configuration.email.templateVersion")
                                .value(2))
                .andExpect(
                        jsonPath("$.preview.nodeRequests[1].body.configuration.email.connectorId")
                                .value(8));
        mvc.perform(post(path + "/confirm"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
        mvc.perform(post(path + "/confirm"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
        verify(drafts).insertNodes(storedDraft.get().preview());
    }

    @Test
    void rejectsGeneratedJourneyWithoutStarter() throws Exception {
        var email =
                new Node(
                        "email",
                        null,
                        null,
                        ActivationNodeType.EMAIL,
                        "Giới thiệu CNTT",
                        TEMPLATE,
                        null);
        aiResult.set(
                new Result(Outcome.GENERATED, "Tuyển sinh", SEGMENT, List.of(email), List.of()));

        var path = submitDraft();
        mvc.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.error", containsString("SCHEDULED")));
        mvc.perform(post(path + "/confirm")).andExpect(status().isConflict());
    }

    @Test
    void returnsClarificationForMissingJourneyDetails() throws Exception {
        aiResult.set(
                new Result(
                        Outcome.NEEDS_INPUT,
                        null,
                        null,
                        List.of(),
                        List.of("Thiếu thời điểm bắt đầu.")));

        mvc.perform(get(submitDraft()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NEEDS_INPUT"))
                .andExpect(jsonPath("$.preview.issue").value("Thiếu thời điểm bắt đầu."));
    }

    @Test
    void usesSavedZnsMappingAndRejectsCrossChannelTemplate() throws Exception {
        var start =
                new Node(
                        "start",
                        null,
                        null,
                        ActivationNodeType.SCHEDULED,
                        "Start",
                        null,
                        json.readTree(
                                """
                                {"scheduled":{"startAt":"2027-01-15T01:00:00Z"}}
                                """));
        var zns = new Node("zns", "start", null, ActivationNodeType.ZNS, "ZNS", "zns-only", null);
        aiResult.set(
                new Result(
                        Outcome.GENERATED, "Nhắc lịch", SEGMENT, List.of(start, zns), List.of()));
        mvc.perform(get(submitDraft()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY_FOR_REVIEW"))
                .andExpect(
                        jsonPath("$.preview.nodeRequests[1].body.configuration.zns.connectorId")
                                .value(9))
                .andExpect(
                        jsonPath(
                                        "$.preview.nodeRequests[1].body.configuration.zns.fieldMappings[0].cdpFieldId")
                                .value("1"));

        var invalid =
                new Node(
                        "email",
                        "start",
                        null,
                        ActivationNodeType.EMAIL,
                        "Email",
                        "zns-only",
                        null);
        aiResult.set(
                new Result(
                        Outcome.GENERATED,
                        "Nhắc lịch",
                        SEGMENT,
                        List.of(start, invalid),
                        List.of()));
        mvc.perform(get(submitDraft()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.error", containsString("nằm ngoài danh mục")));
    }

    @Test
    void readsLegacyUuidPreview() throws Exception {
        var segment = UUID.randomUUID();
        var connector = UUID.randomUUID();
        var template = UUID.randomUUID();
        var preview =
                json.readValue(
                        """
                        {"modelStatus":"GENERATED","segmentIds":["%s"],"nodeRequests":[{"nodeKey":"old-email",
                          "body":{"connectorId":"%s","emailTemplateId":"%s","configuration":{"email":{"senderEmail":"demo@example.invalid"}}}}]}
                        """
                                .formatted(segment, connector, template),
                        Preview.class);
        assertThat(preview.segmentIds()).containsExactly(segment.toString());
        assertThat(preview.nodeRequests().getFirst().body().connectorId()).isEqualTo(connector);
        assertThat(preview.nodeRequests().getFirst().body().emailTemplateId()).isEqualTo(template);
    }

    private String submitDraft() throws Exception {
        var result =
                mvc.perform(
                                post("/api/v1/cjo-drafts")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                """
                                                {"description":"Nhắc lịch bảo dưỡng", "segmentIds":[1], "promptVersionId":5}
                                                """))
                        .andExpect(status().isAccepted())
                        .andReturn();
        worker.submit(() -> {}).get(5, TimeUnit.SECONDS);
        return result.getResponse().getHeader("Location");
    }

    private Optional<CjoDraft> findDraft(UUID id) {
        return Optional.ofNullable(storedDraft.get()).filter(draft -> draft.id().equals(id));
    }

    private boolean updateDraft(
            UUID id, Status expected, Status next, Preview preview, String error) {
        var draft = findDraft(id).orElseThrow();
        if (draft.status() != expected) {
            return false;
        }
        storedDraft.set(
                new CjoDraft(
                        draft.id(),
                        draft.campaignId(),
                        draft.promptVersionId(),
                        draft.description(),
                        next,
                        preview,
                        error));
        return true;
    }
}
