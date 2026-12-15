package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller;

import java.util.UUID;
import lombok.extern.slf4j.Slf4j;

@Slf4j
final class LocalOperationLog {
    private LocalOperationLog() {}

    static void completed(String action, String resource, Object resourceId) {
        log.info("CJO operation completed action={} resource={} resourceId={} eventId={}",
                action, resource, resourceId, UUID.randomUUID());
    }
}
