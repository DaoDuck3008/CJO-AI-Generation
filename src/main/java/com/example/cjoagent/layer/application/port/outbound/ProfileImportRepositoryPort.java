package com.example.cjoagent.layer.application.port.outbound;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

import com.example.cjoagent.layer.domain.model.CdpField;

public interface ProfileImportRepositoryPort {
    List<CdpField> fields(boolean activeOnly);

    CdpField addField(String code, String label, CdpField.Type type, boolean required);

    void updateField(long id, String label, boolean required);

    void deactivateField(long id);

    Batch batch(UUID id);

    List<Batch> recent(int offset, int limit);

    int count();

    List<Row> rows(UUID id, int after, int limit, String status);

    void save(Batch batch, List<Row> rows);

    <T> Optional<T> locked(Function<Work, T> work);

    interface Work {
        boolean ownsLock();

        Optional<Batch> seed(String version);

        Optional<Batch> oldestConfirmed();

        void confirm(UUID id);

        List<Row> pending(UUID id, int limit);

        void update(Row row, String status, String message);

        void waitToRetry(UUID id, String message);

        void finish(UUID id);
    }

    record Batch(
            UUID id,
            String source,
            String seedVersion,
            String checksum,
            List<CdpField> columns,
            List<String> ignoredColumns,
            String schemaKey,
            String status,
            String lastError,
            boolean ready,
            Instant createdAt,
            String fileName,
            int totalRows,
            int succeededRows,
            int invalidRows) {}

    record Row(
            UUID importId,
            int number,
            String externalId,
            String profileId,
            String status,
            String error) {}

    class Missing extends RuntimeException {}

    class DuplicateField extends RuntimeException {}
}
