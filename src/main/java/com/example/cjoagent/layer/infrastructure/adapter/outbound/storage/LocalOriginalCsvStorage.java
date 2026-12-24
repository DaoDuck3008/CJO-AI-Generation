package com.example.cjoagent.layer.infrastructure.adapter.outbound.storage;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.example.cjoagent.layer.application.port.outbound.OriginalCsvStoragePort;

@Component
@ConditionalOnProperty(name = "cjo.profiles.storage", havingValue = "local")
public class LocalOriginalCsvStorage implements OriginalCsvStoragePort {
    private final Path root;

    public LocalOriginalCsvStorage(@Value("${cjo.profiles.local-dir}") String root) {
        this.root = Path.of(root);
    }

    /** Lưu CSV gốc theo ID đợt. Nếu ghi dở, xóa tệp chưa hoàn tất trước khi báo lỗi. */
    @Override
    public boolean create(UUID importId, InputStream content, long contentLength)
            throws IOException {
        var path = path(importId);
        Files.createDirectories(path.getParent());
        try {
            Files.copy(content, path);
            return true;
        } catch (FileAlreadyExistsException ex) {
            return false;
        } catch (IOException ex) {
            Files.deleteIfExists(path);
            throw ex;
        }
    }

    /** Đọc tệp CSV local theo ID đợt và báo riêng nếu tệp đã mất. */
    @Override
    public InputStream open(UUID importId) throws IOException {
        try {
            return Files.newInputStream(path(importId));
        } catch (NoSuchFileException ex) {
            throw new FileNotFoundException(importId.toString());
        }
    }

    private Path path(UUID importId) {
        return root.resolve(OriginalCsvStoragePort.objectKey(importId));
    }
}
