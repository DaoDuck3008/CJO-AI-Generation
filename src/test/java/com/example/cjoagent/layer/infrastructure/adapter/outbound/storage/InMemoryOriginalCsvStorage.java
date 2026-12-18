package com.example.cjoagent.layer.infrastructure.adapter.outbound.storage;

import java.io.ByteArrayInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.example.cjoagent.layer.application.port.outbound.OriginalCsvStorage;

final class InMemoryOriginalCsvStorage implements OriginalCsvStorage {
    private final Map<String, byte[]> objects = new ConcurrentHashMap<>();

    @Override
    public boolean create(UUID importId, InputStream content, long contentLength)
            throws IOException {
        String key = OriginalCsvStorage.objectKey(importId);
        byte[] bytes = content.readAllBytes();
        if (bytes.length != contentLength) {
            throw new IOException("CSV content length differs from the declared length");
        }
        return objects.putIfAbsent(key, bytes) == null;
    }

    @Override
    public InputStream open(UUID importId) throws IOException {
        String key = OriginalCsvStorage.objectKey(importId);
        byte[] bytes = objects.get(key);
        if (bytes == null) {
            throw new FileNotFoundException(key);
        }
        return new ByteArrayInputStream(bytes);
    }
}
