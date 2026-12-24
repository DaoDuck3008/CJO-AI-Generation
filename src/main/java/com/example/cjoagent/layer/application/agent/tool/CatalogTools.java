package com.example.cjoagent.layer.application.agent.tool;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Stream;

import org.springframework.stereotype.Component;

import com.example.cjoagent.layer.application.agent.tool.AgentToolRegistry.Parameter;
import com.example.cjoagent.layer.application.agent.tool.AgentToolRegistry.Tool;
import com.example.cjoagent.layer.application.port.outbound.ProfileImportRepositoryPort;
import com.example.cjoagent.layer.application.service.CampaignService;
import com.example.cjoagent.layer.application.service.ChannelResourceService;
import com.example.cjoagent.layer.application.service.ChannelResourceService.Channel;
import com.example.cjoagent.layer.application.service.ChannelResourceService.Template;
import com.example.cjoagent.layer.application.service.ProfileService;
import com.example.cjoagent.layer.application.service.SegmentService;
import com.example.cjoagent.layer.domain.model.PageQuery;
import com.fasterxml.jackson.databind.JsonNode;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class CatalogTools {
    static final Map<String, Parameter> SEARCH =
            Map.of(
                    "query", Parameter.text("Từ khóa, bỏ trống để liệt kê.", 160),
                    "page",
                            Parameter.positiveInteger(
                                    "Trang, bắt đầu từ 1.", false, Integer.MAX_VALUE),
                    "limit",
                            Parameter.positiveInteger(
                                    "Số kết quả mỗi trang, mặc định 10.", false, 25));

    private final CampaignService campaigns;
    private final SegmentService segments;
    private final ProfileService profiles;
    private final ChannelResourceService channels;

    /** Định nghĩa công cụ đọc danh mục cùng phép chiếu dữ liệu dành cho model. */
    List<Tool> definitions() {
        var id = Parameter.positiveInteger("ID lấy từ kết quả tra cứu.", true, Long.MAX_VALUE);
        var profileTools =
                List.of(
                        new Tool(
                                "search_campaigns",
                                "Tìm Campaign theo tên, kể cả Campaign chưa có Journey.",
                                SEARCH,
                                this::searchCampaigns),
                        new Tool(
                                "search_segments",
                                "Tìm Segment theo tên.",
                                SEARCH,
                                this::searchSegments),
                        new Tool(
                                "get_segment",
                                "Đọc Segment và điều kiện đã lưu.",
                                Map.of("id", id),
                                input -> segments.get(input.get("id").longValue())),
                        new Tool(
                                "list_profile_fields",
                                "Tra mã, nhãn và kiểu thuộc tính hồ sơ.",
                                SEARCH,
                                this::listFields));
        return Stream.concat(
                        profileTools.stream(),
                        Stream.of(Channel.EMAIL, Channel.ZNS)
                                .flatMap(channel -> channelTools(channel, id).stream()))
                .toList();
    }

    private List<Tool> channelTools(Channel channel, Parameter id) {
        String name = channel == Channel.EMAIL ? "Email" : "ZNS";
        String key = channel.name().toLowerCase(Locale.ROOT);
        return List.of(
                new Tool(
                        "search_" + key + "_templates",
                        "Tìm mẫu " + name + " theo mã hoặc tên.",
                        SEARCH,
                        input -> searchTemplates(channel, input)),
                new Tool(
                        "get_" + key + "_template",
                        "Đọc metadata và biến của phiên bản mẫu " + name + ".",
                        Map.of(
                                "id",
                                id,
                                "version",
                                Parameter.positiveInteger(
                                        "Phiên bản, bỏ qua để lấy bản hiện hành.",
                                        false,
                                        Integer.MAX_VALUE)),
                        input -> getTemplate(channel, input)),
                new Tool(
                        "list_" + key + "_connections",
                        "Tra kết nối " + name + " theo mã, tên hoặc nhà cung cấp.",
                        SEARCH,
                        input -> listConnections(channel, input)));
    }

    private Object searchCampaigns(JsonNode input) {
        return campaigns.list(
                new PageQuery(
                        input.path("query").asText("").strip(),
                        input.path("page").asInt(1),
                        input.path("limit").asInt(10),
                        PageQuery.Direction.ASC));
    }

    private Object searchSegments(JsonNode input) {
        String query = query(input);
        return page(
                segments.list().stream()
                        .filter(segment -> matches(query, segment.name()))
                        .map(segment -> new SegmentSummary(segment.id(), segment.name()))
                        .toList(),
                input);
    }

    private Object listFields(JsonNode input) {
        String query = query(input);
        return page(profiles.fields(), field -> matches(query, field.code(), field.label()), input);
    }

    private Object searchTemplates(Channel channel, JsonNode input) {
        String query = query(input);
        return page(
                channels.templates(channel).stream()
                        .filter(
                                template ->
                                        matches(query, template.code(), template.content().name()))
                        .map(this::summarize)
                        .toList(),
                input);
    }

    private Object getTemplate(Channel channel, JsonNode input) {
        Integer version = input.has("version") ? input.get("version").intValue() : null;
        var template = channels.template(input.get("id").longValue(), version);
        if (template.channel() != channel) {
            throw new ProfileImportRepositoryPort.Missing();
        }
        return new TemplateDetail(summarize(template), template.content().variables());
    }

    private Object listConnections(Channel channel, JsonNode input) {
        String query = query(input);
        return page(
                channels.connections().stream()
                        .filter(connection -> connection.channel() == channel)
                        .filter(
                                connection ->
                                        matches(
                                                query,
                                                connection.code(),
                                                connection.name(),
                                                connection.provider()))
                        .map(
                                connection ->
                                        new ConnectionSummary(
                                                connection.id(),
                                                connection.code(),
                                                connection.name(),
                                                connection.provider(),
                                                connection.demo(),
                                                connection.status()))
                        .toList(),
                input);
    }

    private TemplateSummary summarize(Template template) {
        return new TemplateSummary(
                template.id(),
                template.code(),
                template.content().name(),
                template.version(),
                template.content().connectorId());
    }

    private String query(JsonNode input) {
        return input.path("query").asText("").strip().toLowerCase(Locale.ROOT);
    }

    private boolean matches(String query, String... values) {
        for (String value : values) {
            if (value != null && value.toLowerCase(Locale.ROOT).contains(query)) {
                return true;
            }
        }
        return false;
    }

    private <T> Page<T> page(List<T> items, Predicate<T> filter, JsonNode input) {
        return page(items.stream().filter(filter).toList(), input);
    }

    private <T> Page<T> page(List<T> items, JsonNode input) {
        int page = input.path("page").asInt(1);
        int limit = input.path("limit").asInt(10);
        int start = (int) Math.min((page - 1L) * limit, items.size());
        int end = start + Math.min(limit, items.size() - start);
        return new Page<>(items.subList(start, end), page, limit, items.size(), end < items.size());
    }

    private record Page<T>(List<T> items, int page, int limit, int total, boolean hasNext) {}

    private record SegmentSummary(long id, String name) {}

    private record TemplateSummary(
            long id, String code, String name, int version, long connectorId) {}

    private record TemplateDetail(
            TemplateSummary template, List<ChannelResourceService.Variable> variables) {}

    private record ConnectionSummary(
            long id, String code, String name, String provider, boolean demo, String status) {}
}
