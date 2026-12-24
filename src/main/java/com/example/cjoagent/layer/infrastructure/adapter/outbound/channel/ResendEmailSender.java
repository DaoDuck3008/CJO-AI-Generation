package com.example.cjoagent.layer.infrastructure.adapter.outbound.channel;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.*;

import com.example.cjoagent.layer.application.port.outbound.JourneyChannelSenderPort.Result;
import com.example.cjoagent.layer.application.port.outbound.JourneySendRepositoryPort.Message;
import com.example.cjoagent.layer.application.port.outbound.JourneySendRepositoryPort.Outcome;
import com.example.cjoagent.layer.application.service.ResendWebhookService;
import com.example.cjoagent.layer.application.support.JourneyEmailSettings;
import com.fasterxml.jackson.databind.JsonNode;

@Component
public class ResendEmailSender {
    private final RestClient http;
    private final Environment environment;
    private final JourneyEmailSettings settings;

    @org.springframework.beans.factory.annotation.Autowired
    public ResendEmailSender(
            RestClient.Builder builder, Environment environment, JourneyEmailSettings settings) {
        this(createClient(builder), environment, settings);
    }

    ResendEmailSender(RestClient http, Environment environment, JourneyEmailSettings settings) {
        this.http = http;
        this.environment = environment;
        this.settings = settings;
    }

    private static RestClient createClient(RestClient.Builder builder) {
        var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        var factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(Duration.ofSeconds(10));
        return builder.clone().baseUrl("https://api.resend.com").requestFactory(factory).build();
    }

    /** Gửi đúng payload đã lưu và đối chiếu bằng ID do Resend trả về. */
    public Result send(Message message, JsonNode payload) {
        if (!settings.live()) {
            return failed("RESEND_DISABLED");
        }
        var route = payload.path("route");
        var from = route.path("from").asText();
        if (from.isBlank()) {
            return failed("RESEND_FROM_MISSING");
        }
        var ref = route.path("secretRef").asText();
        if (!ref.matches("RESEND_API_KEY(?:_[A-Z0-9_]{1,100})?")) {
            return failed("RESEND_SECRET_REF_MISSING");
        }
        var apiKey = environment.getProperty(ref, "");
        if (apiKey.isBlank() && "RESEND_API_KEY".equals(ref)) {
            apiKey = environment.getProperty("resend.api-key", "");
        }
        if (apiKey.isBlank()) {
            return failed("RESEND_API_KEY_MISSING");
        }
        var content = payload.path("content");
        var subject = content.path("title").asText();
        var html = content.path("body").asText();
        if (subject.isBlank() || html.isBlank()) {
            return failed("RESEND_CONTENT_INVALID");
        }
        var body =
                Map.of(
                        "from",
                        from,
                        "to",
                        List.of(message.recipient()),
                        "subject",
                        subject,
                        "html",
                        html,
                        "tags",
                        List.of(
                                Map.of(
                                        "name",
                                        ResendWebhookService.OPERATION_TAG,
                                        "value",
                                        message.idempotencyKey().toString())));
        var token = apiKey.strip();
        try {
            var response =
                    http.post()
                            .uri("/emails")
                            .headers(headers -> headers.setBearerAuth(token))
                            .header("Idempotency-Key", message.idempotencyKey().toString())
                            .contentType(MediaType.APPLICATION_JSON)
                            .body(body)
                            .retrieve()
                            .body(JsonNode.class);
            var id = response == null ? "" : response.path("id").asText();
            return id.isBlank()
                    ? new Result(Outcome.UNKNOWN, null, "RESEND_RESPONSE_WITHOUT_ID")
                    : new Result(Outcome.ACCEPTED, id, "RESEND_ACCEPTED");
        } catch (RestClientResponseException ex) {
            int status = ex.getStatusCode().value();
            var outcome =
                    status == 429
                            ? Outcome.RETRY
                            : (status == 408 || status == 409 || status >= 500
                                    ? Outcome.UNKNOWN
                                    : Outcome.FAILED);
            return new Result(outcome, null, "RESEND_HTTP_" + status);
        } catch (RestClientException ex) {
            return new Result(Outcome.UNKNOWN, null, "RESEND_RESPONSE_UNAVAILABLE");
        }
    }

    private static Result failed(String code) {
        return new Result(Outcome.FAILED, null, code);
    }
}
