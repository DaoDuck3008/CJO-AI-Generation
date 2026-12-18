package com.example.cjoagent;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.example.cjoagent.layer.application.service.ChannelResources;
import com.example.cjoagent.layer.application.service.ChannelResources.Channel;
import com.example.cjoagent.layer.application.service.ProfileService;
import com.example.cjoagent.layer.domain.model.CdpField;
import com.fasterxml.jackson.databind.ObjectMapper;

@EnabledIfEnvironmentVariable(named = "CJO_DB_NAME", matches = "cjo_phase02_channel_test")
@SpringBootTest(
        properties = {"cjo.generation.deepseek.api-key=smoke-test", "cjo.profiles.storage=local"})
@AutoConfigureMockMvc
class ChannelResourcesSmokeTest {
    @Autowired ChannelResources resources;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired org.springframework.test.web.servlet.MockMvc mvc;
    @MockitoBean ProfileService profiles;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add(
                "spring.datasource.url",
                () ->
                        "jdbc:mysql://127.0.0.1:"
                                + System.getenv("CJO_DB_PORT")
                                + "/cjo_phase02_channel_test");
    }

    @Test
    void keepsDemoEditsAndPreviewsWithValidation() throws Exception {
        var seed =
                new ResourceDatabasePopulator(
                        new ClassPathResource("db/migration/R__seed_demo_channel_resources.sql"));
        seed.execute(jdbc.getDataSource());
        assertThat(resources.connections()).hasSize(2);
        assertThat(resources.templates(Channel.EMAIL)).hasSize(2);
        assertThat(resources.templates(Channel.ZNS)).hasSize(2);

        var email = resources.templates(Channel.EMAIL).getLast();
        var content = email.content();
        when(profiles.fields())
                .thenReturn(
                        jdbc.query(
                                "SELECT * FROM cdp_fields",
                                (rs, i) ->
                                        new CdpField(
                                                rs.getLong("id"),
                                                rs.getString("code"),
                                                rs.getString("label"),
                                                CdpField.Type.valueOf(rs.getString("field_type")),
                                                rs.getBoolean("required"))));
        var updated =
                new ChannelResources.Content(
                        content.name(),
                        content.connectorId(),
                        content.providerTemplateCode(),
                        content.unit(),
                        content.title(),
                        content.body() + "<p>Đã sửa</p>",
                        content.button(),
                        content.variables());
        var input =
                new ChannelResources.TemplateInput(
                        email.channel(), email.code() + "-edited", updated);
        var next = resources.saveTemplate(email.id(), input);
        seed.execute(jdbc.getDataSource());
        assertThat(resources.templates(Channel.EMAIL)).hasSize(2);
        assertThat(resources.template(email.id(), null)).isEqualTo(next);
        assertThat(resources.template(email.id(), email.version()).content())
                .isEqualTo(email.content());

        when(profiles.get(org.mockito.ArgumentMatchers.anyString()))
                .thenReturn(
                        new ProfileService.Profile(
                                "sample",
                                "sample",
                                Map.of(
                                        "full_name",
                                        "<script>x</script>",
                                        "maintenance_date",
                                        "2027-01-15")));
        mvc.perform(
                        post("/api/v1/message-templates/preview")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        json.writeValueAsBytes(
                                                Map.of("template", input, "profileId", "sample"))))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.body", org.hamcrest.Matchers.containsString("&lt;script&gt;")));
        var consulting = resources.templates(Channel.ZNS).getFirst();
        var preview =
                resources.preview(
                        new ChannelResources.TemplateInput(
                                consulting.channel(), consulting.code(), consulting.content()),
                        "sample");
        assertThat(preview.values()).anyMatch(value -> value.issue() != null);
        mvc.perform(get("/api/v1/channel-connectors"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].secret").doesNotExist());
    }
}
