package com.example.cjopoc.layer.application.port.outbound;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import com.example.cjopoc.layer.domain.model.DemoResources;

public interface DemoResourcesPort {
    DemoResources read();

    default DemoResources readForSegments(Set<UUID> segmentIds) {
        var catalog = read();
        var segments = catalog.segments().entrySet().stream()
                .filter(entry -> segmentIds.contains(entry.getValue().id()))
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
        return catalog.withSegments(segments);
    }
}
