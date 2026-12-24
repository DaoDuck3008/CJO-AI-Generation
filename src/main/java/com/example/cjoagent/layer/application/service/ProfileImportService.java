package com.example.cjoagent.layer.application.service;

import java.io.ByteArrayInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.core.io.ClassPathResource;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.example.cjoagent.layer.application.port.outbound.OriginalCsvStoragePort;
import com.example.cjoagent.layer.application.port.outbound.ProfileImportRepositoryPort;
import com.example.cjoagent.layer.application.port.outbound.ProfileImportRepositoryPort.Batch;
import com.example.cjoagent.layer.application.port.outbound.ProfileImportRepositoryPort.Row;
import com.example.cjoagent.layer.application.port.outbound.ProfileImportRepositoryPort.Work;
import com.example.cjoagent.layer.application.port.outbound.ProfileIndexPort;
import com.example.cjoagent.layer.application.support.ProfileCsv;
import com.example.cjoagent.layer.domain.model.CdpField;
import com.example.cjoagent.layer.domain.model.ProfileValues;
import com.example.cjoagent.layer.domain.model.ProfileValues.Invalid;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
public class ProfileImportService {
    private static final String SEED_VERSION = "profiles-v1";
    private static final int CHUNK = 100;
    private final ProfileImportRepositoryPort repository;
    private final OriginalCsvStoragePort storage;
    private final ProfileIndexPort index;
    private final ProfileService profiles;

    public ProfileImportService(
            ProfileImportRepositoryPort repository,
            OriginalCsvStoragePort storage,
            ProfileIndexPort index,
            ProfileService profiles) {
        this.repository = repository;
        this.storage = storage;
        this.index = index;
        this.profiles = profiles;
    }

    /** Phân tích CSV, lưu tệp gốc rồi tạo đợt xem trước cùng kết quả kiểm tra từng dòng. */
    public Batch upload(InputStream upload, String fileName) {
        try {
            var bytes = read(upload);
            var fields = profiles.fields();
            var parsed = ProfileCsv.parse(bytes, fields);
            var id = UUID.randomUUID();
            if (!storage.create(id, new ByteArrayInputStream(bytes), bytes.length)) {
                throw new IOException("Import object already exists.");
            }
            return save(id, "CSV", null, baseName(fileName), bytes, fields, parsed);
        } catch (IOException ex) {
            throw new ProfileIndexPort.Unavailable("Không lưu được CSV gốc.", ex);
        }
    }

    /** Dùng lại đợt seed cùng phiên bản nếu đã có và đưa đợt xem trước vào hàng đợi. */
    public Batch seed() {
        return repository
                .locked(
                        work -> {
                            var batch = work.seed(SEED_VERSION).orElseGet(this::prepareSeed);
                            confirm(work, batch);
                            return repository.batch(batch.id());
                        })
                .orElseThrow(ProfileService::busy);
    }

    /** Xác nhận trong phạm vi khóa xử lý hồ sơ, rồi trả trạng thái hiện tại để client theo dõi. */
    public Batch confirm(UUID id) {
        return repository
                .locked(
                        work -> {
                            confirm(work, repository.batch(id));
                            return repository.batch(id);
                        })
                .orElseThrow(ProfileService::busy);
    }

    /** Đọc thông tin đợt nhập theo ID để client theo dõi trạng thái. */
    public Batch get(UUID id) {
        return repository.batch(id);
    }

    /** Đọc một trang lịch sử đợt nhập, đánh số từ 1. */
    public History history(int page, int size) {
        if (page < 1 || page > 100_000 || size < 1 || size > 100) {
            throw new Invalid("page", "Trang hoặc kích thước trang không hợp lệ.");
        }
        return new History(repository.recent((page - 1) * size, size), repository.count());
    }

    public record History(List<Batch> items, int total) {}

    /** Đọc theo số dòng. Khi còn xem trước, giải mã thuộc tính từ CSV gốc đã đối chiếu. */
    public Rows rows(UUID id, int after, String status) {
        var batch = repository.batch(id);
        int pageSize = 50;
        var records = repository.rows(id, after, pageSize + 1, status);
        var sourceRows = new SourceRows(batch);
        var page =
                records.stream()
                        .limit(pageSize)
                        .map(
                                row -> {
                                    Map<String, Object> attributes = new LinkedHashMap<>();
                                    if (batch.status().equals("PREVIEW")) {
                                        var source = sourceRows.get(row.number());
                                        if (source != null) {
                                            for (var field : batch.columns()) {
                                                String key = Long.toString(field.id());
                                                if (source.patch().containsKey(key)) {
                                                    var value = source.patch().get(key);
                                                    attributes.put(
                                                            field.code(),
                                                            value == null
                                                                    ? null
                                                                    : ProfileValues.decode(
                                                                            field.type(), value));
                                                }
                                            }
                                        }
                                    }
                                    return new RowView(
                                            row.number(),
                                            row.externalId(),
                                            row.status(),
                                            row.error(),
                                            attributes);
                                })
                        .toList();
        return new Rows(page, records.size() > pageSize ? page.getLast().number() : null);
    }

    /** Xuất các dòng lỗi thành CSV UTF-8 để sửa tệp nguồn. */
    public String errorReport(UUID id) {
        repository.batch(id);
        var report = new StringBuilder("\uFEFFline,external_id,error\r\n");
        for (var row : repository.rows(id, 0, ProfileCsv.MAX_BYTES, "INVALID")) {
            report.append(row.number())
                    .append(',')
                    .append(cell(row.externalId()))
                    .append(',')
                    .append(cell(row.error()))
                    .append("\r\n");
        }
        return report.toString();
    }

    /** Thêm dấu nháy đầu ô giống công thức để bảng tính không thực thi nội dung người dùng. */
    private static String cell(String value) {
        var text = value == null ? "" : value;
        if (!text.isEmpty() && "=+-@\t\r".indexOf(text.charAt(0)) >= 0) {
            text = "'" + text;
        }
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }

    private static String baseName(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return null;
        }
        var name =
                fileName.substring(
                        Math.max(fileName.lastIndexOf('/'), fileName.lastIndexOf('\\')) + 1);
        return name.length() > 255 ? name.substring(0, 255) : name;
    }

    /** Đọc fixture theo phiên bản rồi dùng cùng bộ phân tích và cách lưu metadata với CSV tải lên. */
    private Batch prepareSeed() {
        try (var stream = source(null, SEED_VERSION)) {
            var bytes = read(stream);
            var fields = profiles.fields();
            var parsed = ProfileCsv.parse(bytes, fields);
            return save(UUID.randomUUID(), "SEED", SEED_VERSION, null, bytes, fields, parsed);
        } catch (IOException ex) {
            throw new IllegalStateException("Không đọc được bộ hồ sơ mẫu " + SEED_VERSION, ex);
        }
    }

    /** Lưu checksum, ánh xạ cột và khóa schema cùng trạng thái ban đầu của từng dòng trong MySQL. */
    private Batch save(
            UUID id,
            String source,
            String seedVersion,
            String fileName,
            byte[] bytes,
            List<CdpField> fields,
            ProfileCsv.Parsed parsed) {
        var batch =
                new Batch(
                        id,
                        source,
                        seedVersion,
                        ProfileValues.hash(bytes),
                        parsed.mapped(),
                        parsed.ignored(),
                        schemaKey(fields, parsed.mapped(), parsed.ignored()),
                        "PREVIEW",
                        null,
                        true,
                        null,
                        fileName,
                        0,
                        0,
                        0);
        var rows =
                parsed.rows().stream()
                        .map(
                                row ->
                                        new Row(
                                                id,
                                                row.number(),
                                                row.externalId(),
                                                row.profileId(),
                                                row.error() == null ? "PENDING" : "INVALID",
                                                row.error()))
                        .toList();
        repository.save(batch, rows);
        return repository.batch(id);
    }

    /** Chỉ chuyển đợt xem trước sang hàng đợi sau khi đối chiếu schema thuộc tính của tệp. */
    private void confirm(Work work, Batch batch) {
        if (!batch.status().equals("PREVIEW")) {
            return;
        }
        if (!batch.schemaKey()
                .equals(schemaKey(profiles.fields(), batch.columns(), batch.ignoredColumns()))) {
            throw new ProfileService.Conflict(
                    "Định nghĩa thuộc tính đã đổi. Hãy tải CSV lên và xem trước lại.");
        }
        work.confirm(batch.id());
    }

    /** Mỗi nhịp worker xử lý đợt xác nhận sớm nhất nếu đã tới thời điểm có thể xử lý. */
    @Scheduled(fixedDelayString = "${cjo.profiles.worker-delay-ms:1000}")
    public void processNext() {
        repository.locked(
                work -> {
                    work.oldestConfirmed()
                            .filter(Batch::ready)
                            .ifPresent(batch -> process(work, batch));
                    return true;
                });
    }

    /** Xử lý một lô dòng mỗi nhịp. Khi lỗi kho dữ liệu tạm thời, đặt thời điểm thử lại cho đợt. */
    private void process(Work work, Batch batch) {
        try {
            var pending = work.pending(batch.id(), CHUNK);
            if (pending.isEmpty()) {
                work.finish(batch.id());
                return;
            }
            index.ensureMapping(repository.fields(false));
            var fields = profiles.fields();
            SourceRows sourceRows = new SourceRows(batch);
            for (var row : pending) {
                processRow(work, row, fields, sourceRows);
            }
            if (work.pending(batch.id(), 1).isEmpty()) {
                work.finish(batch.id());
                log.info(
                        "CJO operation completed action=finish_import resource=profile_import"
                                + " resourceId={} eventId={}",
                        batch.id(),
                        UUID.randomUUID());
            }
        } catch (ProfileIndexPort.Unavailable ex) {
            if (work.ownsLock()) {
                work.waitToRetry(batch.id(), ex.getMessage());
            }
            log.warn("Profile import waiting importId={}", batch.id(), ex);
        }
    }

    /**
     * Dùng cặp ID đợt và số dòng làm dấu ghi. Khi ES đã lưu đúng dấu, chỉ xác minh tài liệu tra cứu được rồi hoàn tất trạng thái MySQL.
     * Nếu chưa có dấu, đối chiếu nguồn CSV trước khi ghi để tránh áp dụng nhầm dữ liệu.
     */
    private void processRow(Work work, Row row, List<CdpField> fields, SourceRows sourceRows) {
        var operation = row.importId() + ":" + row.number();
        work.update(row, "WRITING", null);
        try {
            var previous = index.find(row.profileId()).orElse(null);
            if (previous != null && operation.equals(previous.operation())) {
                if (!previous.externalId().equals(row.externalId())) {
                    throw new Invalid(
                            "external_id", "Mã hồ sơ không khớp định danh Elasticsearch.");
                }
                index.verifyVisible(row.profileId(), operation);
            } else {
                var data = sourceRows.get(row.number());
                if (data == null
                        || data.error() != null
                        || !row.externalId().equals(data.externalId())) {
                    throw new Invalid("file", "Dòng nguồn không khớp phiên bản đã xác nhận.");
                }
                profiles.importRow(
                        work,
                        row.profileId(),
                        row.externalId(),
                        operation,
                        data.patch(),
                        fields,
                        previous);
            }
            work.update(row, "SUCCEEDED", null);
        } catch (Invalid ex) {
            work.update(row, "INVALID", ex.getMessage());
        }
    }

    /** Mở tệp tải lên theo ID đợt hoặc mở fixture trong classpath theo phiên bản seed. */
    private InputStream source(UUID id, String version) throws IOException {
        return version == null
                ? storage.open(id)
                : new ClassPathResource("sample-data/" + version + ".csv").getInputStream();
    }

    private static byte[] read(InputStream stream) throws IOException {
        var bytes = stream.readNBytes(ProfileCsv.MAX_BYTES + 1);
        if (bytes.length > ProfileCsv.MAX_BYTES) {
            throw new Invalid("file", "Tệp CSV vượt giới hạn 5 MiB.");
        }
        return bytes;
    }

    /** Tính dấu kiểm tra từ thuộc tính liên quan tới tệp và trường bắt buộc để phát hiện schema đổi sau khi xem trước. */
    private static String schemaKey(
            List<CdpField> fields, List<CdpField> columns, List<String> ignored) {
        var codes = columns.stream().map(CdpField::code).collect(Collectors.toSet());
        codes.addAll(ignored);
        var scope =
                fields.stream()
                        .filter(field -> field.required() || codes.contains(field.code()))
                        .map(
                                field ->
                                        field.id()
                                                + ":"
                                                + field.code()
                                                + ":"
                                                + field.type()
                                                + ":"
                                                + field.required())
                        .toList();
        return ProfileValues.hash(String.join("\n", scope).getBytes(StandardCharsets.UTF_8));
    }

    private class SourceRows {
        private final Batch batch;
        private Map<Integer, ProfileCsv.Row> rows;

        SourceRows(Batch batch) {
            this.batch = batch;
        }

        /** Đọc và phân tích nguồn một lần trong lô hiện tại sau khi đối chiếu checksum với bản đã lưu. */
        ProfileCsv.Row get(int number) {
            if (rows == null) {
                try (var stream = source(batch.id(), batch.seedVersion())) {
                    var bytes = read(stream);
                    if (!ProfileValues.hash(bytes).equals(batch.checksum())) {
                        throw new Invalid("file", "Nội dung nguồn đã thay đổi sau khi xem trước.");
                    }
                    rows =
                            ProfileCsv.parse(bytes, batch.columns()).rows().stream()
                                    .collect(
                                            Collectors.toMap(
                                                    ProfileCsv.Row::number, Function.identity()));
                } catch (FileNotFoundException ex) {
                    throw new Invalid("file", "CSV gốc đã hết hạn hoặc không còn trong kho.");
                } catch (IOException ex) {
                    throw new UncheckedSource("Kho CSV tạm thời không truy cập được.", ex);
                }
            }
            return rows.get(number);
        }
    }

    public record RowView(
            int number,
            String externalId,
            String status,
            String error,
            Map<String, Object> attributes) {}

    public record Rows(List<RowView> items, Integer nextCursor) {}

    private static class UncheckedSource extends ProfileIndexPort.Unavailable {
        UncheckedSource(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
