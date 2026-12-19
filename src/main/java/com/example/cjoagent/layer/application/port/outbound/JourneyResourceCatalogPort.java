package com.example.cjoagent.layer.application.port.outbound;

import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.example.cjoagent.layer.domain.model.JourneyResourceCatalog;

public interface JourneyResourceCatalogPort {
    JourneyResourceCatalog read();

    default JourneyResourceCatalog readForSegments(Set<Long> segmentIds) {
        var catalog = read();
        var segments =
                catalog.segments().entrySet().stream()
                        .filter(entry -> segmentIds.contains(entry.getValue().id()))
                        .collect(
                                Collectors.toUnmodifiableMap(
                                        Map.Entry::getKey, Map.Entry::getValue));
        return catalog.withSegments(segments);
    }
}
