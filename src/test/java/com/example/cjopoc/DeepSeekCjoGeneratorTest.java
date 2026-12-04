package com.example.cjopoc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.example.cjopoc.layer.application.port.outbound.CjoGenerationPort.GenerationException;
import com.example.cjopoc.layer.domain.model.CjoDraft.Outcome;
import com.example.cjopoc.layer.domain.model.PromptVersion;
import com.example.cjopoc.layer.infrastructure.adapter.outbound.deepseek.DeepSeekCjoGenerator;
import com.example.cjopoc.layer.infrastructure.adapter.outbound.local.ClasspathDemoResources;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class DeepSeekCjoGeneratorTest {
    private static final String URL = "https://api.deepseek.com/chat/completions";
    private final ObjectMapper json = new ObjectMapper();
    private final RestClient.Builder builder = RestClient.builder().baseUrl("https://api.deepseek.com")
            .defaultHeaders(headers -> headers.setBearerAuth("test-only"));
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final DeepSeekCjoGenerator generator = new DeepSeekCjoGenerator(builder.build(), json, "deepseek-flash",
            2000);

    @Test
    void sendsPromptAndAliasesAndReadsTheModelOutput() throws Exception {
        server.expect(requestTo(URL)).andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer test-only"))
                .andExpect(request -> {
                    var body = json.readTree(((MockClientHttpRequest) request).getBodyAsBytes());
                    assertThat(body.path("model").asText()).isEqualTo("deepseek-flash");
                    assertThat(body.path("response_format").path("type").asText()).isEqualTo("json_object");
                    assertThat(body.path("thinking").path("type").asText()).isEqualTo("disabled");
                    assertThat(body.path("max_tokens").asInt()).isEqualTo(2000);
                    assertThat(body.path("messages").get(0).path("content").asText())
                            .contains("Phiên bản prompt test", "nodeTypes", "ZNS", "PHONE")
                            .doesNotContain("cntt_quan_tam", "Nội dung người dùng");
                    var userData = json.readTree(body.path("messages").get(1).path("content").asText());
                    assertThat(userData.path("description").asText()).isEqualTo("Nội dung người dùng");
                    assertThat(userData.path("allowedResources").path("znsTemplates")
                            .path("zns_xac_nhan_tu_van").path("requiredParameters").size()).isEqualTo(2);
                    assertThat(userData.toString()).contains("cntt_quan_tam", "hoan_tat_ho_so")
                            .doesNotContain("30000000-0000-4000-8000-000000000001", "senderEmail", "zns-demo-101");
                })
                .andRespond(withSuccess(response("stop",
                        "{\"status\":\"NEEDS_INPUT\",\"issues\":[\"Thiếu nhánh false\"]}"),
                        MediaType.APPLICATION_JSON));

        var result = generate();
        assertThat(result.status()).isEqualTo(Outcome.NEEDS_INPUT);
        assertThat(result.issues()).containsExactly("Thiếu nhánh false");
        assertThat(result.usage().model()).isEqualTo("deepseek-flash");
        assertThat(result.usage().promptTokens()).isEqualTo(120);
        assertThat(result.usage().completionTokens()).isEqualTo(25);
        assertThat(result.usage().totalTokens()).isEqualTo(145);
        assertThat(result.usage().details().path("prompt_cache_hit_tokens").asInt()).isEqualTo(32);
        server.verify();
    }

    @Test
    void readsAllSegmentsSelection() throws Exception {
        server.expect(requestTo(URL)).andRespond(withSuccess(response("stop",
                "{\"status\":\"GENERATED\",\"name\":\"All\",\"useAllSegments\":true,\"nodes\":[]}"),
                MediaType.APPLICATION_JSON));

        var result = generate();
        assertThat(result.useAllSegments()).isTrue();
        assertThat(result.segmentKey()).isNull();
        server.verify();
    }

    @Test
    void rejectsTruncatedOutput() throws Exception {
        assertInvalidResponse("length", "{", "dừng trước khi hoàn tất");
    }

    @Test
    void rejectsBlankOutput() throws Exception {
        assertInvalidResponse("stop", "  ", "JSON rỗng");
    }

    @Test
    void rejectsInvalidJsonWithoutExposingProviderContent() throws Exception {
        assertInvalidResponse("stop", "{thong-tin}\"", "sai định dạng CJO");
    }

    @Test
    void rejectsBackendOnlyFieldsInModelOutput() throws Exception {
        assertInvalidResponse("stop", "{\"status\":\"GENERATED\",\"connectorId\":\"spoofed\"}",
                "sai định dạng CJO");
    }

    @Test
    void rejectsTrailingContent() throws Exception {
        assertInvalidResponse("stop", "{\"status\":\"GENERATED\"} {}", "sai định dạng CJO");
    }

    @Test
    void reportsHttpFailureWithoutExposingProviderContent() throws Exception {
        server.expect(requestTo(URL))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).body("provider-response-body"));
        assertThatThrownBy(this::generate).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("DeepSeek trả HTTP 429.");
        server.verify();
    }

    private void assertInvalidResponse(String reason, String content, String message) throws Exception {
        server.expect(requestTo(URL)).andRespond(withSuccess(response(reason, content), MediaType.APPLICATION_JSON));
        assertThatThrownBy(this::generate).isInstanceOfSatisfying(GenerationException.class, error -> {
            assertThat(error).hasMessageContaining(message);
            assertThat(error.usage().totalTokens()).isEqualTo(145);
        });
        server.verify();
    }

    private String response(String reason, String content) throws Exception {
        var body = json.createObjectNode().put("model", "deepseek-flash");
        body.putArray("choices").addObject().put("finish_reason", reason).putObject("message").put("content", content);
        body.putObject("usage").put("prompt_tokens", 120).put("completion_tokens", 25)
                .put("total_tokens", 145).put("prompt_cache_hit_tokens", 32);
        return json.writeValueAsString(body);
    }

    private com.example.cjopoc.layer.application.port.outbound.CjoGenerationPort.Result generate() throws Exception {
        return generator.generate("Nội dung người dùng", new PromptVersion(2, "v2", "Phiên bản prompt test"),
                new ClasspathDemoResources(json).read());
    }
}
