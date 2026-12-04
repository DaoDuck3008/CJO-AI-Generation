package com.example.cjopoc;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import com.example.cjopoc.layer.domain.enum_constant.ActivationNodeType;
import com.example.cjopoc.layer.infrastructure.adapter.outbound.local.ClasspathDemoResources;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class DemoFixturesTest {
    @Test
    void fixturesMatchSeedCatalogAndCjoLinks() throws Exception {
        var mapper = new ObjectMapper();
        var catalog = new ClasspathDemoResources(mapper).read();
        var seed = Files.readString(Path.of("src/main/resources/data.sql"));
        try (var files = Files.list(Path.of("demo/cases"))) {
            var cases = files.filter(path -> path.toString().endsWith(".json")).sorted().toList();
            assertThat(cases).hasSize(10);
            var actions = new HashSet<String>();
            var outcomes = new HashSet<String>();
            for (var file : cases) {
                var fixture = mapper.readTree(file.toFile());
                var expected = fixture.path("expected");
                var outcome = expected.path("modelStatus").asText();
                outcomes.add(outcome);
                var input = fixture.path("input");
                assertThat(input.path("description").asText()).isNotBlank();
                assertThat(input.path("segmentIds")).isNotEmpty().allSatisfy(segmentId ->
                        assertThat(catalog.segments().values()).anyMatch(segment ->
                                segment.id().toString().equals(segmentId.asText())));
                if (input.has("campaignId")) {
                    assertThat(seed).contains(input.path("campaignId").asText());
                    if (outcome.equals("GENERATED")) {
                        assertThat(expected.path("activationRequest").path("campaignId"))
                                .isEqualTo(input.path("campaignId"));
                    }
                }
                if (!outcome.equals("GENERATED")) {
                    assertThat(expected.path("nodeRequests").size()).isZero();
                    assertThat(expected.path("issue").asText()).isNotBlank();
                    continue;
                }

                assertThat(catalog.segments()).containsKey(expected.path("segmentKey").asText());
                assertThat(expected.path("activationRequest").path("activationTypeId").asText())
                        .isEqualTo(catalog.activationTypeId().toString());
                assertThat(seed).contains(expected.path("activationRequest").path("campaignId").asText());
                var refs = new HashMap<String, ActivationNodeType>();
                var branches = new HashSet<Boolean>();
                int roots = 0;
                for (var request : expected.path("nodeRequests")) {
                    var body = request.path("body");
                    var type = ActivationNodeType.valueOf(body.path("type").asText());
                    assertThat(body.path("category").asText()).isEqualTo(type.getCategory().name());
                    if (body.path("previousId").isNull()) {
                        roots++;
                        assertThat(type).isEqualTo(ActivationNodeType.SCHEDULED);
                    } else {
                        var parentType = refs.get(body.path("previousId").asText());
                        assertThat(parentType).isNotNull();
                        if (parentType == ActivationNodeType.CHECK_INTERACTION) {
                            assertThat(body.path("previousCheck").isBoolean()).isTrue();
                            assertThat(branches.add(body.path("previousCheck").booleanValue())).isTrue();
                        } else {
                            assertThat(body.path("previousCheck").isNull()).isTrue();
                        }
                    }
                    assertThat(refs.put(request.path("referenceId").asText(), type)).isNull();
                    var config = body.path("configuration");
                    if (type == ActivationNodeType.CHECK_INTERACTION) {
                        var interaction = config.path("checkInteraction");
                        var action = interaction.path("action").asText();
                        actions.add(action);
                        if (action.equals("SENT")) {
                            assertThat(interaction.path("status").asText()).isEqualTo("SUCCESS");
                        } else {
                            assertThat(interaction.has("status")).isFalse();
                        }
                    }
                    if (type == ActivationNodeType.EMAIL) {
                        assertThat(body.path("connectorId").asText())
                                .isEqualTo(catalog.emailChannel().connectorId().toString());
                        assertThat(body.path("credentialId").asText())
                                .isEqualTo(catalog.emailChannel().credentialId().toString());
                        assertThat(config.path("email").path("senderEmail").asText())
                                .isEqualTo(catalog.emailChannel().senderEmail());
                        assertThat(catalog.templates().values())
                                .anyMatch(template -> template.id().toString().equals(body.path("emailTemplateId").asText()));
                    }
                }
                assertThat(roots).isEqualTo(1);
                assertThat(branches).isEqualTo(refs.containsValue(ActivationNodeType.CHECK_INTERACTION)
                        ? Set.of(true, false) : Set.of());
            }
            assertThat(actions).containsExactlyInAnyOrder("CLICK", "VIEW", "SENT");
            assertThat(outcomes).containsExactlyInAnyOrder("GENERATED", "NEEDS_INPUT", "UNSUPPORTED");
        }
    }
}
