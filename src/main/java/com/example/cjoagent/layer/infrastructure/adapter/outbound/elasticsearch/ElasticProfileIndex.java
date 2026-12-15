package com.example.cjoagent.layer.infrastructure.adapter.outbound.elasticsearch;

import com.example.cjoagent.layer.application.port.outbound.ProfileIndex;
import com.example.cjoagent.layer.domain.model.CdpField;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Component
public class ElasticProfileIndex implements ProfileIndex {
    private final RestClient client;
    private final ObjectMapper mapper;
    private final String index;

    public ElasticProfileIndex(RestClient.Builder builder, ObjectMapper mapper,
            @Value("${cjo.profiles.elastic-url}") String url, @Value("${cjo.profiles.index}") String index) {
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.client = builder.baseUrl(url).requestFactory(factory).build();
        this.mapper = mapper;
        this.index = index;
    }

    @Override
    public void ensureMapping(List<CdpField> fields) {
        var attributes = fields.stream().collect(Collectors.toMap(field -> Long.toString(field.id()),
                field -> Map.of("type", field.type().elasticType())));
        var mapping = Map.of("dynamic", "strict", "properties", Map.of(
                "profile_id", Map.of("type", "keyword"),
                "external_id", Map.of("type", "keyword"),
                "operation", Map.of("type", "keyword"),
                "attributes", Map.of("dynamic", "strict", "properties", attributes)));
        try {
            client.put().uri("/{index}/_mapping", index).body(mapping).retrieve().toBodilessEntity();
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() != 404) throw unavailable(ex);
            createIndex(mapping);
        } catch (RestClientException ex) {
            throw unavailable(ex);
        }
    }

    private void createIndex(Map<String, Object> mapping) {
        try {
            client.put().uri("/{index}", index)
                    .body(Map.of("settings", Map.of("number_of_replicas", 0), "mappings", mapping))
                    .retrieve().toBodilessEntity();
        } catch (RestClientResponseException ex) {
            if (!ex.getResponseBodyAsString().contains("resource_already_exists_exception")) throw unavailable(ex);
            call(() -> client.put().uri("/{index}/_mapping", index).body(mapping).retrieve().toBodilessEntity());
        } catch (RestClientException ex) {
            throw unavailable(ex);
        }
    }

    @Override
    public Optional<Document> find(String id) {
        try {
            var result = client.get().uri("/{index}/_doc/{id}", index, id).retrieve().body(JsonNode.class);
            return Optional.of(document(result));
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404 && !ex.getResponseBodyAsString().contains("index_not_found_exception")) {
                return Optional.empty();
            }
            throw unavailable(ex);
        } catch (RestClientException ex) {
            throw unavailable(ex);
        }
    }

    @Override
    public boolean write(Document document, Document previous) {
        String condition = previous == null ? "op_type=create"
                : "if_seq_no=" + previous.sequence() + "&if_primary_term=" + previous.primaryTerm();
        var body = Map.of("profile_id", document.id(), "external_id", document.externalId(),
                "operation", document.operation(), "attributes", document.attributes());
        try {
            var result = client.put().uri("/{index}/_doc/{id}?refresh=wait_for&" + condition, index, document.id())
                    .body(body).retrieve().body(JsonNode.class);
            requireComplete(result);
            return true;
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 409) return false;
            throw unavailable(ex);
        } catch (RestClientException ex) {
            throw unavailable(ex);
        }
    }

    @Override
    public void verifyVisible(String id, String operation) {
        var refresh = call(() -> client.post().uri("/{index}/_refresh", index).retrieve().body(JsonNode.class));
        requireComplete(refresh);
        var query = Map.of("bool", Map.of("filter", List.of(
                Map.of("term", Map.of("profile_id", id)), Map.of("term", Map.of("operation", operation)))));
        var result = search(Map.of("size", 1, "query", query));
        if (result.isEmpty()) throw new Unavailable("Chưa xác nhận được hồ sơ trong truy vấn Elasticsearch.");
    }

    @Override
    public List<Document> list(String after, int size) {
        var sort = List.of(Map.of("profile_id", "asc"));
        return search(after == null ? Map.of("size", size, "sort", sort)
                : Map.of("size", size, "sort", sort, "search_after", List.of(after)));
    }

    private List<Document> search(Map<String, Object> query) {
        var result = call(() -> client.post().uri("/{index}/_search?allow_partial_search_results=false", index)
                .body(query).retrieve().body(JsonNode.class));
        requireComplete(result);
        List<Document> documents = new ArrayList<>();
        result.path("hits").path("hits").forEach(hit -> documents.add(document(hit)));
        return documents;
    }

    private void requireComplete(JsonNode result) {
        if (result == null || result.path("timed_out").asBoolean() || result.path("_shards").path("failed").asInt() > 0) {
            throw new Unavailable("Elasticsearch chưa trả về kết quả hoàn chỉnh.");
        }
    }

    private Document document(JsonNode result) {
        var source = result.path("_source");
        return new Document(source.path("profile_id").asText(), source.path("external_id").asText(),
                mapper.convertValue(source.path("attributes"), new TypeReference<>() {}),
                source.path("operation").asText(), result.path("_seq_no").asLong(), result.path("_primary_term").asLong());
    }

    private <T> T call(java.util.function.Supplier<T> request) {
        try {
            return request.get();
        } catch (RestClientException ex) {
            throw unavailable(ex);
        }
    }

    private Unavailable unavailable(RestClientException ex) {
        return new Unavailable("Elasticsearch tạm thời không truy cập được.", ex);
    }
}
