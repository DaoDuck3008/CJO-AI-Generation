package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.example.cjoagent.layer.application.service.JourneyGraphValidator;
import com.example.cjoagent.layer.application.service.JourneyTimeService;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation.Issue;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation.Mode;
import com.example.cjoagent.layer.domain.model.JourneyGraphValidation.Severity;
import com.example.cjoagent.layer.domain.model.JourneyNodeConfig.Scheduled;
import com.fasterxml.jackson.databind.ObjectMapper;

class JourneyGraphControllerTest {
    private static final String PATH = "/api/v1/journey-graphs/validate";
    private static final UUID NODE_ID = UUID.fromString("12345678-1234-1234-1234-123456789abc");
    private static final UUID SOURCE_ID = UUID.fromString("87654321-1234-1234-1234-123456789abc");
    private final JourneyGraphValidator validator = mock(JourneyGraphValidator.class);
    private final MockMvc mvc =
            MockMvcBuilders.standaloneSetup(
                            new JourneyGraphController(
                                    validator,
                                    new JourneyGraphRequestReader(
                                            new ObjectMapper().findAndRegisterModules()),
                                    new JourneyTimeService()))
                    .setControllerAdvice(new ApiExceptionHandler())
                    .addFilters(new RequestIdFilter())
                    .build();

    @Test
    void readsTypedConfigurationAndReturnsIssuesAndSourcesInAValidationResponse() throws Exception {
        when(validator.validate(any(), eq(Mode.PUBLISH)))
                .thenAnswer(
                        call -> {
                            var graph =
                                    call
                                            .<com.example.cjoagent.layer.domain.model.JourneyGraph>
                                                    getArgument(0);
                            assertThat(graph.metadata().timeZone()).isEqualTo("Asia/Ho_Chi_Minh");
                            assertThat(graph.nodes().getFirst().configuration())
                                    .isEqualTo(
                                            new Scheduled(Instant.parse("2027-01-15T02:00:00Z")));
                            return new JourneyGraphValidation(
                                    false,
                                    List.of(
                                            new Issue(
                                                    "BRANCH_UNCONNECTED",
                                                    "Nối nhánh hoặc chọn Kết thúc.",
                                                    Severity.ERROR,
                                                    NODE_ID,
                                                    "NOT_MATCHING",
                                                    null)),
                                    Map.of(NODE_ID, SOURCE_ID));
                        });

        mvc.perform(
                        post(PATH)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body("{\"startAt\":\"2027-01-15T09:00:00+07:00\"}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.issues[0].nodeId").value(NODE_ID.toString()))
                .andExpect(jsonPath("$.issues[0].branchKey").value("NOT_MATCHING"))
                .andExpect(jsonPath("$.interactionSources." + NODE_ID).value(SOURCE_ID.toString()));
    }

    @Test
    void rejectsInvalidTypesWithProblemDetailAndRequestId() throws Exception {
        mvc.perform(
                        post(PATH)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body("{\"startAt\":123}")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INVALID_JSON"))
                .andExpect(jsonPath("$.field").value("graph.nodes.0.configuration.startAt"))
                .andExpect(
                        result ->
                                assertThat(
                                                new ObjectMapper()
                                                        .readTree(
                                                                result.getResponse()
                                                                        .getContentAsString())
                                                        .path("requestId")
                                                        .asText())
                                        .isEqualTo(result.getResponse().getHeader("X-Request-Id")));
        verifyNoInteractions(validator);
    }

    private String body(String configuration) {
        return """
        {
          "mode": "PUBLISH",
          "graph": {
            "segmentIds": [1],
            "nodes": [{
              "id": "%s", "type": "SCHEDULED", "label": "Starter",
              "position": { "x": 1, "y": 2 }, "configuration": %s
            }],
            "edges": []
          }
        }
        """
                .formatted(NODE_ID, configuration);
    }
}
