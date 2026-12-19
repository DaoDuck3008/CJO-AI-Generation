package com.example.cjoagent.layer.application.service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.cjoagent.layer.application.port.outbound.JourneyResourceCatalogPort;
import com.example.cjoagent.layer.domain.model.CdpField;
import com.example.cjoagent.layer.domain.model.JourneyResourceCatalog;
import com.example.cjoagent.layer.domain.model.JourneyResourceCatalog.Channel;
import com.example.cjoagent.layer.domain.model.JourneyResourceCatalog.Connection;
import com.example.cjoagent.layer.domain.model.JourneyResourceCatalog.Resource;
import com.example.cjoagent.layer.domain.model.JourneyResourceCatalog.SendTemplate;
import com.example.cjoagent.layer.domain.model.JourneyResourceCatalog.TemplateVariable;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StoredJourneyCatalog implements JourneyResourceCatalogPort {
    // Preserve the CJO activation type used by the existing draft contract.
    private static final UUID CJO_TYPE_ID = UUID.fromString("20000000-0000-4000-8000-000000000001");

    private final SegmentService segments;
    private final ProfileService profiles;
    private final ChannelResources resources;

    /** Đọc Segment, CDPField, kết nối và mẫu hiện hành trong giao dịch chỉ đọc trên MySQL. */
    @Override
    public JourneyResourceCatalog read() {
        var savedSegments =
                segments.list().stream()
                        .collect(
                                Collectors.toMap(
                                        segment -> "segment_" + segment.id(),
                                        segment -> new Resource(segment.id(), segment.name())));
        var fields = profiles.fields();
        var fieldsById =
                fields.stream().collect(Collectors.toMap(CdpField::id, Function.identity()));
        var fieldsByCode =
                fields.stream().collect(Collectors.toMap(CdpField::code, Function.identity()));
        var connections =
                resources.connections().stream()
                        .collect(
                                Collectors.toMap(
                                        ChannelResources.Connection::id,
                                        item ->
                                                new Connection(
                                                        item.id(),
                                                        Channel.valueOf(item.channel().name()),
                                                        item.code(),
                                                        item.name(),
                                                        item.provider(),
                                                        item.status())));
        return new JourneyResourceCatalog(
                CJO_TYPE_ID,
                savedSegments,
                templates(ChannelResources.Channel.EMAIL, connections, fieldsById),
                templates(ChannelResources.Channel.ZNS, connections, fieldsById),
                fieldsByCode,
                connections);
    }

    /** Gộp mẫu với kết nối và CDPField. Chỉ đưa vào catalog các mẫu có cấu hình và ánh xạ phù hợp. */
    private Map<String, SendTemplate> templates(
            ChannelResources.Channel channel,
            Map<Long, Connection> connections,
            Map<Long, CdpField> fields) {
        var catalog = new LinkedHashMap<String, SendTemplate>();
        for (var template : resources.templates(channel)) {
            var content = template.content();
            var connector = connections.get(content.connectorId());
            if (connector == null
                    || !channel.name().equals(connector.channel().name())
                    || "MISSING_CONFIGURATION".equals(connector.status())) {
                continue;
            }
            if (content.variables().stream()
                    .anyMatch(
                            variable ->
                                    !fields.containsKey(variable.fieldId())
                                            || fields.get(variable.fieldId()).type()
                                                    != variable.type())) {
                continue;
            }
            var variables =
                    content.variables().stream()
                            .map(
                                    variable ->
                                            new TemplateVariable(
                                                    variable.name(),
                                                    variable.fieldId(),
                                                    fields.get(variable.fieldId()).code(),
                                                    variable.type(),
                                                    variable.required()))
                            .toList();
            catalog.put(
                    template.code(),
                    new SendTemplate(
                            template.id(),
                            content.name(),
                            content.title(),
                            connector.id(),
                            template.version(),
                            channel == ChannelResources.Channel.ZNS
                                    ? content.providerTemplateCode()
                                    : null,
                            variables));
        }
        return catalog;
    }
}
