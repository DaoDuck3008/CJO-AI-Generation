package com.example.cjoagent.layer.infrastructure.adapter.outbound.elasticsearch;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.example.cjoagent.layer.application.port.outbound.ProfileIndexPort;
import com.example.cjoagent.layer.domain.model.CdpField;
import com.example.cjoagent.layer.domain.model.SegmentFilter;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

@Component
public class ElasticProfileIndex implements ProfileIndexPort {
    private final RestClient client;
    private final ObjectMapper mapper;
    private final String index;

    public ElasticProfileIndex(
            RestClient.Builder builder,
            ObjectMapper mapper,
            @Value("${cjo.profiles.elastic-url}") String url,
            @Value("${cjo.profiles.index}") String index) {
        var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.client = builder.baseUrl(url).requestFactory(factory).build();
        this.mapper = mapper;
        this.index = index;
    }

    /** Đồng bộ kiểu ES theo ID thuộc tính, giữ mapping tường minh để tránh ES tự suy kiểu từ dữ liệu nhập. */
    @Override
    public void ensureMapping(List<CdpField> fields) {
        var attributes =
                fields.stream()
                        .collect(
                                Collectors.toMap(
                                        field -> Long.toString(field.id()),
                                        field -> Map.of("type", field.type().elasticType())));
        var mapping =
                Map.of(
                        "dynamic",
                        "strict",
                        "properties",
                        Map.of(
                                "profile_id", Map.of("type", "keyword"),
                                "external_id", Map.of("type", "keyword"),
                                "operation", Map.of("type", "keyword"),
                                "attributes",
                                        Map.of("dynamic", "strict", "properties", attributes)));
        try {
            client.put()
                    .uri("/{index}/_mapping", index)
                    .body(mapping)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() != 404) {
                throw unavailable(ex);
            }
            createIndex(mapping);
        } catch (RestClientException ex) {
            throw unavailable(ex);
        }
    }

    /** Tạo index nếu chưa có. Khi một tiến trình khác vừa tạo trước, cập nhật mapping trên index đó. */
    private void createIndex(Map<String, Object> mapping) {
        try {
            client.put()
                    .uri("/{index}", index)
                    .body(Map.of("settings", Map.of("number_of_replicas", 0), "mappings", mapping))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            if (!ex.getResponseBodyAsString().contains("resource_already_exists_exception")) {
                throw unavailable(ex);
            }
            call(
                    () ->
                            client.put()
                                    .uri("/{index}/_mapping", index)
                                    .body(mapping)
                                    .retrieve()
                                    .toBodilessEntity());
        } catch (RestClientException ex) {
            throw unavailable(ex);
        }
    }

    /** Đọc thuộc tính, dấu thao tác và phiên bản của tài liệu để dùng khi ghi có điều kiện. */
    @Override
    public Optional<Document> find(String id) {
        try {
            var result =
                    client.get()
                            .uri("/{index}/_doc/{id}", index, id)
                            .retrieve()
                            .body(JsonNode.class);
            return Optional.of(document(result));
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404
                    && !ex.getResponseBodyAsString().contains("index_not_found_exception")) {
                return Optional.empty();
            }
            throw unavailable(ex);
        } catch (RestClientException ex) {
            throw unavailable(ex);
        }
    }

    @Override
    public List<Document> findAll(Collection<String> ids) {
        return ids.isEmpty()
                ? List.of()
                : search(
                        Map.of(
                                "query",
                                Map.of("terms", Map.of("profile_id", ids)),
                                "size",
                                ids.size()));
    }

    /**
     * Tạo có điều kiện hoặc cập nhật theo sequence number và primary term để tránh ghi đè bản mới hơn.
     * Chờ refresh trước khi báo ghi thành công. Trả false khi ES báo xung đột phiên bản.
     */
    @Override
    public boolean write(Document document, Document previous) {
        String condition =
                previous == null
                        ? "op_type=create"
                        : "if_seq_no="
                                + previous.sequence()
                                + "&if_primary_term="
                                + previous.primaryTerm();
        var body =
                Map.of(
                        "profile_id",
                        document.id(),
                        "external_id",
                        document.externalId(),
                        "operation",
                        document.operation(),
                        "attributes",
                        document.attributes());
        try {
            var result =
                    client.put()
                            .uri(
                                    "/{index}/_doc/{id}?refresh=wait_for&" + condition,
                                    index,
                                    document.id())
                            .body(body)
                            .retrieve()
                            .body(JsonNode.class);
            requireComplete(result);
            return true;
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 409) {
                return false;
            }
            throw unavailable(ex);
        } catch (RestClientException ex) {
            throw unavailable(ex);
        }
    }

    /** Xóa phiên bản đã đọc và chờ refresh để danh sách và Segment thấy kết quả. */
    @Override
    public boolean delete(Document previous) {
        try {
            var result =
                    client.delete()
                            .uri(
                                    "/{index}/_doc/{id}?refresh=wait_for&if_seq_no={seq}&if_primary_term={term}",
                                    index,
                                    previous.id(),
                                    previous.sequence(),
                                    previous.primaryTerm())
                            .retrieve()
                            .body(JsonNode.class);
            requireComplete(result);
            return true;
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 409) {
                return false;
            }
            throw unavailable(ex);
        } catch (RestClientException ex) {
            throw unavailable(ex);
        }
    }

    /** Refresh và xác minh dấu thao tác tra cứu được trước khi worker ghi thành công cho dòng CSV. */
    @Override
    public void verifyVisible(String id, String operation) {
        var refresh =
                call(
                        () ->
                                client.post()
                                        .uri("/{index}/_refresh", index)
                                        .retrieve()
                                        .body(JsonNode.class));
        requireComplete(refresh);
        var query =
                Map.of(
                        "bool",
                        Map.of(
                                "filter",
                                List.of(
                                        Map.of("term", Map.of("profile_id", id)),
                                        Map.of("term", Map.of("operation", operation)))));
        var result = search(Map.of("size", 1, "query", query));
        if (result.isEmpty()) {
            throw new Unavailable("Chưa xác nhận được hồ sơ trong truy vấn Elasticsearch.");
        }
    }

    /** Phân trang theo ID tài liệu với search_after. */
    @Override
    public List<Document> list(String after, int size) {
        return searchPage(Map.of("match_all", Map.of()), after, size);
    }

    /** Tìm theo mã và thông tin liên hệ, áp dụng bộ lọc rồi phân trang theo mã hồ sơ. */
    @Override
    public List<Document> search(
            String text,
            ContactFilter contact,
            Sort sort,
            List<CdpField> fields,
            String after,
            int size) {
        return find(text, contact, sort, null, fields, after, size).documents();
    }

    @Override
    public SearchResult find(
            String text,
            ContactFilter contact,
            Sort sort,
            Filter attributes,
            List<CdpField> fields,
            String after,
            int size) {
        var paths =
                fields.stream()
                        .filter(field -> field.type() == CdpField.Type.TEXT)
                        .collect(
                                Collectors.toMap(
                                        CdpField::code, field -> "attributes." + field.id()));
        var filters = new ArrayList<Map<String, ?>>();
        if (!text.isEmpty()) {
            var pattern =
                    "*" + text.replace("\\", "\\\\").replace("*", "\\*").replace("?", "\\?") + "*";
            var searchable = new ArrayList<String>(List.of("external_id"));
            for (var code : List.of("full_name", "email", "phone")) {
                if (paths.containsKey(code)) {
                    searchable.add(paths.get(code));
                }
            }
            var matches =
                    searchable.stream()
                            .map(
                                    path ->
                                            Map.of(
                                                    "wildcard",
                                                    Map.of(
                                                            path,
                                                            Map.of(
                                                                    "value",
                                                                    pattern,
                                                                    "case_insensitive",
                                                                    true))))
                            .toList();
            filters.add(Map.of("bool", Map.of("should", matches, "minimum_should_match", 1)));
        }
        var email = exists(paths.get("email"));
        var phone = exists(paths.get("phone"));
        switch (contact) {
            case HAS_EMAIL -> filters.add(email);
            case HAS_PHONE -> filters.add(phone);
            case NO_CONTACT ->
                    filters.add(Map.of("bool", Map.of("must_not", List.of(email, phone))));
            case ALL -> {}
        }
        if (attributes != null) {
            filters.add(audienceQuery(List.of(attributes)));
        }
        var request = new HashMap<String, Object>();
        request.put("query", Map.of("bool", Map.of("filter", filters)));
        request.put("size", size);
        request.put("track_total_hits", true);
        request.put(
                "sort", List.of(Map.of("external_id", sort == Sort.EXTERNAL_ASC ? "asc" : "desc")));
        if (after != null) {
            request.put("search_after", List.of(after));
        }
        return searchResult(request);
    }

    private static Map<String, ?> exists(String path) {
        return path == null
                ? Map.of("match_none", Map.of())
                : Map.of("exists", Map.of("field", path));
    }

    /** Ghép các mệnh đề Segment theo ALL hoặc ANY rồi truy vấn theo thứ tự ID. */
    @Override
    public List<Document> match(
            SegmentFilter.Mode mode,
            List<SegmentFilter.EncodedCondition> conditions,
            String after,
            int size) {
        var clauses = conditions.stream().map(ElasticProfileIndex::clause).toList();
        var query =
                mode == SegmentFilter.Mode.ALL
                        ? Map.of("filter", clauses)
                        : Map.of("should", clauses, "minimum_should_match", 1);
        return searchPage(Map.of("bool", query), after, size);
    }

    /** Chuyển một điều kiện đã định kiểu sang DSL của ES. Phép khác yêu cầu thuộc tính có mặt. */
    private static Map<String, ?> clause(SegmentFilter.EncodedCondition condition) {
        var field = "attributes." + condition.fieldId();
        var exists = Map.of("exists", Map.of("field", field));
        return switch (condition.operator()) {
            case EMPTY -> Map.of("bool", Map.of("must_not", exists));
            case NOT_EMPTY -> exists;
            case EQ -> Map.of("term", Map.of(field, condition.values().getFirst()));
            case NE ->
                    Map.of(
                            "bool",
                            Map.of(
                                    "filter",
                                    exists,
                                    "must_not",
                                    Map.of("term", Map.of(field, condition.values().getFirst()))));
            case IN -> Map.of("terms", Map.of(field, condition.values()));
            case GT, GTE, LT, LTE ->
                    Map.of(
                            "range",
                            Map.of(
                                    field,
                                    Map.of(
                                            condition.operator().name().toLowerCase(Locale.ROOT),
                                            condition.values().getFirst())));
        };
    }

    private List<Document> searchPage(Map<String, Object> query, String after, int size) {
        return searchPage(query, after, size, Map.of("profile_id", "asc"));
    }

    private List<Document> searchPage(
            Map<String, Object> query, String after, int size, Map<String, String> sort) {
        var body = new HashMap<String, Object>();
        body.put("query", query);
        body.put("size", size);
        body.put("sort", List.of(sort));
        if (after != null) {
            body.put("search_after", List.of(after));
        }
        return search(body);
    }

    @Override
    public SearchResult matchAny(List<Filter> filters, String after, int size) {
        if (filters.isEmpty()) {
            return new SearchResult(List.of(), 0);
        }
        var body = new HashMap<String, Object>();
        body.put("query", audienceQuery(filters));
        body.put("size", size);
        body.put("track_total_hits", true);
        body.put("sort", List.of(Map.of("profile_id", "asc")));
        if (after != null) {
            body.put("search_after", List.of(after));
        }
        return searchResult(body);
    }

    @Override
    public void checkAvailability() {
        call(() -> client.head().uri("/").retrieve().toBodilessEntity());
    }

    private Map<String, Object> audienceQuery(List<Filter> filters) {
        var query =
                filters.stream()
                        .map(
                                filter -> {
                                    var clauses =
                                            filter.conditions().stream()
                                                    .map(ElasticProfileIndex::clause)
                                                    .toList();
                                    return Map.of(
                                            "bool",
                                            filter.mode() == SegmentFilter.Mode.ALL
                                                    ? Map.of("filter", clauses)
                                                    : Map.of(
                                                            "should",
                                                            clauses,
                                                            "minimum_should_match",
                                                            1));
                                })
                        .toList();
        return Map.of("bool", Map.of("should", query, "minimum_should_match", 1));
    }

    @Override
    public void scanAudience(
            List<Filter> filters, int size, java.util.function.Consumer<List<String>> page) {
        if (filters.isEmpty()) {
            return;
        }
        var opened =
                call(
                        () ->
                                client.post()
                                        .uri(
                                                "/{index}/_pit?keep_alive=1m&allow_partial_search_results=false",
                                                index)
                                        .retrieve()
                                        .body(JsonNode.class));
        requireComplete(opened);
        var pit = opened.path("id").asText();
        if (pit.isBlank()) {
            throw new Unavailable("Elasticsearch không trả mã PIT.");
        }
        try {
            JsonNode after = null;
            while (true) {
                var body = new HashMap<String, Object>();
                body.put("pit", Map.of("id", pit, "keep_alive", "1m"));
                body.put("query", audienceQuery(filters));
                body.put("size", size);
                body.put("sort", List.of(Map.of("profile_id", "asc")));
                body.put("_source", List.of("profile_id"));
                if (after != null) {
                    body.put("search_after", after);
                }
                var result =
                        call(
                                () ->
                                        client.post()
                                                .uri("/_search?allow_partial_search_results=false")
                                                .body(body)
                                                .retrieve()
                                                .body(JsonNode.class));
                requireComplete(result);
                pit = result.path("pit_id").asText(pit);
                var hits = result.path("hits").path("hits");
                if (!hits.isArray()) {
                    throw new Unavailable("Elasticsearch không trả trang PIT hợp lệ.");
                }
                if (hits.isEmpty()) {
                    return;
                }
                List<String> ids = new ArrayList<>();
                for (var hit : hits) {
                    var id = hit.path("_source").path("profile_id").asText();
                    if (id.isBlank()) {
                        throw new Unavailable("Kết quả PIT thiếu ID hồ sơ.");
                    }
                    ids.add(id);
                }
                var next = hits.get(hits.size() - 1).path("sort");
                if (!next.isArray() || next.isEmpty() || next.equals(after)) {
                    throw new Unavailable("Elasticsearch không trả con trỏ PIT hợp lệ.");
                }
                page.accept(ids);
                after = next;
            }
        } finally {
            try {
                client.method(org.springframework.http.HttpMethod.DELETE)
                        .uri("/_pit")
                        .body(Map.of("id", pit))
                        .retrieve()
                        .toBodilessEntity();
            } catch (org.springframework.web.client.RestClientException ignored) {
                // PIT tự hết hạn nếu Elasticsearch chưa thể đóng.
            }
        }
    }

    private List<Document> search(Map<String, Object> query) {
        return searchResult(query).documents();
    }

    private SearchResult searchResult(Map<String, Object> query) {
        var result =
                call(
                        () ->
                                client.post()
                                        .uri(
                                                "/{index}/_search?allow_partial_search_results=false",
                                                index)
                                        .body(query)
                                        .retrieve()
                                        .body(JsonNode.class));
        requireComplete(result);
        List<Document> documents = new ArrayList<>();
        result.path("hits").path("hits").forEach(hit -> documents.add(document(hit)));
        return new SearchResult(
                documents, result.path("hits").path("total").path("value").asLong());
    }

    /** Báo lỗi tạm thời khi ES timeout hoặc có shard lỗi để tránh sử dụng kết quả dở dang. */
    private void requireComplete(JsonNode result) {
        if (result == null
                || result.path("timed_out").asBoolean()
                || result.path("_shards").path("failed").asInt() > 0) {
            throw new Unavailable("Elasticsearch chưa trả về kết quả hoàn chỉnh.");
        }
    }

    private Document document(JsonNode result) {
        var source = result.path("_source");
        return new Document(
                source.path("profile_id").asText(),
                source.path("external_id").asText(),
                mapper.convertValue(source.path("attributes"), new TypeReference<>() {}),
                source.path("operation").asText(),
                result.path("_seq_no").asLong(),
                result.path("_primary_term").asLong());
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
