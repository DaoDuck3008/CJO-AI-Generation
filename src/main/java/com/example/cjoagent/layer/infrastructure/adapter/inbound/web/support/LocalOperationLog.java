package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.support;

import java.util.UUID;

import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class LocalOperationLog {
    private LocalOperationLog() {}

    /** Ghi log thao tác đã hoàn tất với định danh tài nguyên và mã sự kiện để tra cứu. */
    public static void completed(String action, String resource, Object resourceId) {
        log.info(
                "CJO operation completed action={} resource={} resourceId={} eventId={}",
                action,
                resource,
                resourceId,
                UUID.randomUUID());
    }
}
