package com.example.cjoagent;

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
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import com.example.cjoagent.layer.application.port.outbound.CampaignAndPromptRepositoryPort;
import com.example.cjoagent.layer.application.port.outbound.CjoDraftRepositoryPort;
import com.example.cjoagent.layer.application.port.outbound.CjoGenerationPort.Node;
import com.example.cjoagent.layer.application.port.outbound.CjoGenerationPort.Result;
import com.example.cjoagent.layer.application.service.CjoDraftService;
import com.example.cjoagent.layer.application.service.CjoPreviewMapper;
import com.example.cjoagent.layer.application.service.ReadJourneyCatalogService;
import com.example.cjoagent.layer.domain.enum_constant.ActivationNodeType;
import com.example.cjoagent.layer.domain.model.Campaign;
import com.example.cjoagent.layer.domain.model.CjoDraft;
import com.example.cjoagent.layer.domain.model.CjoDraft.Outcome;
import com.example.cjoagent.layer.domain.model.CjoDraft.Preview;
import com.example.cjoagent.layer.domain.model.CjoDraft.Status;
import com.example.cjoagent.layer.domain.model.PromptVersion;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller.CjoDraftController;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller.JourneyCatalogController;
import com.example.cjoagent.layer.infrastructure.adapter.outbound.local.ClasspathSampleJourneyCatalog;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class JourneyDraftFlowTest {
    private static final String SEGMENT = "cntt_quan_tam";
    private final ObjectMapper json = new ObjectMapper();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final AtomicReference<CjoDraft> storedDraft = new AtomicReference<>();
    private final AtomicReference<Result> aiResult = new AtomicReference<>();
    private final CjoDraftRepositoryPort drafts = mock(CjoDraftRepositoryPort.class);
    private MockMvc mvc;
    private UUID segmentId;

    @BeforeEach
    void setUp() throws Exception {
        var catalog = new ClasspathSampleJourneyCatalog(json);
        segmentId = catalog.read().segments().get(SEGMENT).id();
        var prompt = new PromptVersion(5L, "v5", "Generate a journey draft");
        var resources = mock(CampaignAndPromptRepositoryPort.class);
        when(resources.findCampaigns()).thenReturn(List.of(new Campaign(UUID.randomUUID(), "Tuyển sinh")));
        when(resources.findPromptVersions()).thenReturn(List.of(prompt));
        when(drafts.create(any())).thenAnswer(call -> {
            storedDraft.set(call.getArgument(0));
            return Optional.of(prompt);
        });
        when(drafts.find(any())).thenAnswer(call -> findDraft(call.getArgument(0)));
        when(drafts.lockForConfirmation(any())).thenAnswer(call -> findDraft(call.getArgument(0)));
        when(drafts.transition(any(), any(), any(), nullable(Preview.class), nullable(String.class)))
                .thenAnswer(call -> updateDraft(call.getArgument(0), call.getArgument(1), call.getArgument(2),
                        call.getArgument(3), call.getArgument(4)));
        var service = new CjoDraftService(drafts, resources, catalog,
                (description, version, selectedResources) -> aiResult.get(), new CjoPreviewMapper(), worker);
        mvc = MockMvcBuilders.standaloneSetup(new CjoDraftController(service),
                new JourneyCatalogController(new ReadJourneyCatalogService(resources, catalog)))
                .setControllerAdvice(new com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller.ApiExceptionHandler())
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
                .andExpect(jsonPath("$.resources.segments." + SEGMENT + ".id").value(segmentId.toString()))
                .andExpect(jsonPath("$.promptVersions[0].version").value("v5"));

        var start = new Node("start", null, null, ActivationNodeType.SCHEDULED, "Bắt đầu", null,
                json.readTree("""
                        {"scheduled":{"startAt":"2027-01-15T01:00:00Z"}}
                        """));
        var email = new Node("email", "start", null, ActivationNodeType.EMAIL, "Giới thiệu CNTT",
                "gioi_thieu_cntt", null);
        aiResult.set(new Result(Outcome.GENERATED, "Tuyển sinh", SEGMENT, List.of(start, email), List.of()));

        var path = submitDraft();
        mvc.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY_FOR_REVIEW"))
                .andExpect(jsonPath("$.preview.nodeRequests[1].body.emailTemplateId").exists());
        mvc.perform(post(path + "/confirm"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMED"));
        mvc.perform(post(path + "/confirm"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMED"));
        verify(drafts).insertNodes(storedDraft.get().preview());
    }

    @Test
    void rejectsGeneratedJourneyWithoutStarter() throws Exception {
        var email = new Node("email", null, null, ActivationNodeType.EMAIL, "Giới thiệu CNTT", "gioi_thieu_cntt", null);
        aiResult.set(new Result(Outcome.GENERATED, "Tuyển sinh", SEGMENT, List.of(email), List.of()));

        var path = submitDraft();
        mvc.perform(get(path))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.error", containsString("SCHEDULED")));
        mvc.perform(post(path + "/confirm")).andExpect(status().isConflict());
    }

    @Test
    void returnsClarificationForMissingJourneyDetails() throws Exception {
        aiResult.set(new Result(Outcome.NEEDS_INPUT, null, null, List.of(), List.of("Thiếu thời điểm bắt đầu.")));

        mvc.perform(get(submitDraft()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NEEDS_INPUT"))
                .andExpect(jsonPath("$.preview.issue").value("Thiếu thời điểm bắt đầu."));
    }

    private String submitDraft() throws Exception {
        var result = mvc.perform(post("/api/v1/cjo-drafts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"description":"Gửi email giới thiệu CNTT", "segmentIds":["%s"], "promptVersionId":5}
                                """.formatted(segmentId)))
                .andExpect(status().isAccepted())
                .andReturn();
        worker.submit(() -> {}).get(5, TimeUnit.SECONDS);
        return result.getResponse().getHeader("Location");
    }

    private Optional<CjoDraft> findDraft(UUID id) {
        return Optional.ofNullable(storedDraft.get()).filter(draft -> draft.id().equals(id));
    }

    private boolean updateDraft(UUID id, Status expected, Status next, Preview preview, String error) {
        var draft = findDraft(id).orElseThrow();
        if (draft.status() != expected) {
            return false;
        }
        storedDraft.set(new CjoDraft(draft.id(), draft.campaignId(), draft.promptVersionId(), draft.description(),
                next, preview, error));
        return true;
    }
}
