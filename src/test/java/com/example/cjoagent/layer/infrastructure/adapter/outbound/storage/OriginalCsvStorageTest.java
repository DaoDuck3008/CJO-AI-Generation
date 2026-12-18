package com.example.cjoagent.layer.infrastructure.adapter.outbound.storage;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.example.cjoagent.layer.application.port.outbound.OriginalCsvStorage;

class OriginalCsvStorageTest {
    private final OriginalCsvStorage storage = new InMemoryOriginalCsvStorage();
    private final UUID importId = UUID.fromString("50000000-0000-4000-8000-000000000001");

    @Test
    void keepsOriginalBytesWhenAnImportIsRetried() throws IOException {
        byte[] original = "external_id,name\r\n001,Nguyễn An\r\n".getBytes(UTF_8);
        byte[] replacement = "external_id,name\n002,Other\n".getBytes(UTF_8);
        assertThat(OriginalCsvStorage.objectKey(importId))
                .isEqualTo("imports/50000000-0000-4000-8000-000000000001/original.csv");
        assertThat(storage.create(importId, new ByteArrayInputStream(original), original.length))
                .isTrue();
        assertThat(
                        storage.create(
                                importId,
                                new ByteArrayInputStream(replacement),
                                replacement.length))
                .isFalse();
        try (var saved = storage.open(importId)) {
            assertThat(saved.readAllBytes()).isEqualTo(original);
        }
    }

    @Test
    void aFailedWriteLeavesTheObjectAbsent() {
        assertThatThrownBy(
                        () -> storage.create(importId, new ByteArrayInputStream(new byte[] {1}), 2))
                .isInstanceOf(IOException.class);
        assertThatThrownBy(() -> storage.open(importId)).isInstanceOf(FileNotFoundException.class);
    }
}
