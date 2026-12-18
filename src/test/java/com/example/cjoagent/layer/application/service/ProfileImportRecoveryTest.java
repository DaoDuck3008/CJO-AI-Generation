package com.example.cjoagent.layer.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.example.cjoagent.layer.application.port.outbound.OriginalCsvStorage;
import com.example.cjoagent.layer.application.port.outbound.ProfileImports;
import com.example.cjoagent.layer.application.port.outbound.ProfileIndex;
import com.example.cjoagent.layer.domain.model.CdpField;
import com.example.cjoagent.layer.domain.model.ProfileValues;

class ProfileImportRecoveryTest {
    private final ProfileImports repository = mock(ProfileImports.class);
    private final ProfileImports.Work work = mock(ProfileImports.Work.class);
    private final ProfileIndex index = mock(ProfileIndex.class);
    private final OriginalCsvStorage storage = mock(OriginalCsvStorage.class);
    private final ProfileImportService service =
            new ProfileImportService(
                    repository, storage, index, new ProfileService(repository, index));
    private final UUID importId = UUID.randomUUID();
    private final String profileId = ProfileValues.id("001");
    private final String operation = importId + ":2";
    private final ProfileImports.Row row =
            new ProfileImports.Row(importId, 2, "001", profileId, "WRITING", null);

    @BeforeEach
    void setup() {
        when(repository.locked(any()))
                .thenAnswer(
                        call -> {
                            Function<ProfileImports.Work, Object> callback = call.getArgument(0);
                            return Optional.of(callback.apply(work));
                        });
        when(work.ownsLock()).thenReturn(true);
        when(work.oldestConfirmed())
                .thenReturn(
                        Optional.of(
                                new ProfileImports.Batch(
                                        importId,
                                        "CSV",
                                        null,
                                        "checksum",
                                        List.of(),
                                        List.of(),
                                        "schema",
                                        "QUEUED",
                                        null,
                                        true)));
        when(work.pending(eq(importId), anyInt())).thenReturn(List.of(row), List.of());
        when(index.find(profileId))
                .thenReturn(
                        Optional.of(
                                new ProfileIndex.Document(
                                        profileId, "001", Map.of(), operation, 1, 1)));
    }

    @Test
    void continuesAfterElasticsearchWriteBeforeMysqlUpdateEvenWithoutSource() {
        service.processNext();

        var steps = inOrder(work, index);
        steps.verify(index).verifyVisible(profileId, operation);
        steps.verify(work).update(row, "SUCCEEDED", null);
        steps.verify(work).finish(importId);
        verifyNoInteractions(storage);
    }

    @Test
    void leavesRowWritingWhenRefreshIsUnavailable() {
        doThrow(new ProfileIndex.Unavailable("refresh failed"))
                .when(index)
                .verifyVisible(profileId, operation);

        service.processNext();

        verify(work).update(row, "WRITING", null);
        verify(work).waitToRetry(importId, "refresh failed");
        verifyNoInteractions(storage);
        verify(work, org.mockito.Mockito.never()).finish(importId);
    }

    @Test
    void validatesDuplicateCodesAndExactNumericValuesWhilePreservingText() {
        var fields =
                List.of(
                        new CdpField(1, "value", "Tên", CdpField.Type.TEXT, false),
                        new CdpField(2, "number", "Số", CdpField.Type.INTEGER, false));
        var csv =
                """
                external_id,value,number,unused
                001," Tên, có dấu ",9223372036854775807,n
                abc,foo,0,n
                 abc ,bar,1,n
                Abc,baz,wrong,n
                1,,0,n
                """;
        var parsed = ProfileCsv.parse(csv.getBytes(StandardCharsets.UTF_8), fields);
        assertThat(parsed.ignored()).containsExactly("unused");
        assertThat(parsed.rows().getFirst().patch())
                .containsEntry("1", " Tên, có dấu ")
                .containsEntry("2", Long.MAX_VALUE);
        assertThat(parsed.rows().subList(1, 3))
                .allSatisfy(row -> assertThat(row.error()).contains("trùng"));
        assertThat(parsed.rows().get(3).error()).contains("không hợp lệ");
        assertThat(parsed.rows().getLast().patch()).containsEntry("1", null).containsEntry("2", 0L);
    }

    @Test
    void normalizesOffsetAndZoneWhileRejectingAmbiguousLocalTime() {
        var field = new CdpField(1, "starts_at", "Hẹn", CdpField.Type.DATETIME, false);
        var utc = ProfileValues.encode(field, "2027-01-15T02:00:00Z");
        assertThat(ProfileValues.encode(field, "2027-01-15T09:00:00+07:00")).isEqualTo(utc);
        assertThat(ProfileValues.encode(field, "2027-01-15T09:00:00[Asia/Ho_Chi_Minh]"))
                .isEqualTo(utc);
        assertThatThrownBy(
                        () -> ProfileValues.encode(field, "2026-11-01T01:30:00[America/New_York]"))
                .isInstanceOf(ProfileValues.Invalid.class);
    }
}
