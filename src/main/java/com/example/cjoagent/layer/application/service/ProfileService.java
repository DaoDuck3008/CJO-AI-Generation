package com.example.cjoagent.layer.application.service;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.example.cjoagent.layer.application.port.outbound.ProfileImportRepositoryPort;
import com.example.cjoagent.layer.application.port.outbound.ProfileImportRepositoryPort.Work;
import com.example.cjoagent.layer.application.port.outbound.ProfileIndexPort;
import com.example.cjoagent.layer.application.port.outbound.ProfileIndexPort.Document;
import com.example.cjoagent.layer.application.support.ResourceUsage;
import com.example.cjoagent.layer.application.validation.ProfileConditionValidator;
import com.example.cjoagent.layer.domain.model.CdpField;
import com.example.cjoagent.layer.domain.model.ProfileValues;
import com.example.cjoagent.layer.domain.model.ProfileValues.Invalid;
import com.example.cjoagent.layer.domain.model.SegmentFilter;

@Service
public class ProfileService {
    private final ProfileImportRepositoryPort repository;
    private final ProfileIndexPort index;
    private final ResourceUsage usage;

    public ProfileService(
            ProfileImportRepositoryPort repository, ProfileIndexPort index, ResourceUsage usage) {
        this.repository = repository;
        this.index = index;
        this.usage = usage;
    }

    /** Đọc các CDPField đang hoạt động để tạo hồ sơ và kiểm tra dữ liệu nhập. */
    public List<CdpField> fields() {
        return repository.fields(true);
    }

    /**
     * Kiểm tra mã, tên và kiểu trước khi thêm định nghĩa thuộc tính.
     * Dùng cùng khóa với worker nhập CSV. Chỉ thêm trường bắt buộc khi chỉ mục hồ sơ còn trống.
     */
    public CdpField addField(String rawCode, String label, CdpField.Type type, boolean required) {
        String code = rawCode == null ? "" : rawCode.strip();
        if (!code.matches("[a-z][a-z0-9_]{0,63}") || code.equals("external_id")) {
            throw new Invalid(
                    "code",
                    "Mã field cần chữ thường, số hoặc dấu gạch dưới và không được dùng"
                            + " external_id.");
        }
        if (label == null || label.isBlank() || label.strip().length() > 120) {
            throw new Invalid("label", "Tên field cần từ 1 đến 120 ký tự.");
        }
        if (type == null) {
            throw new Invalid("type", "Cần chọn kiểu field.");
        }
        return repository
                .locked(
                        work -> {
                            if (work.oldestConfirmed().isPresent()) {
                                throw busy();
                            }
                            if (required) {
                                index.ensureMapping(repository.fields(false));
                                if (!index.list(null, 1).isEmpty()) {
                                    throw new Conflict(
                                            "Chỉ thêm field bắt buộc khi kho hồ sơ đang trống.");
                                }
                            }
                            return repository.addField(code, label.strip(), type, required);
                        })
                .orElseThrow(ProfileService::busy);
    }

    /**
     * Tạo hồ sơ thủ công bằng ID suy ra từ {@code external_id}.
     * Giữ khóa khi kiểm tra trùng và ghi ES để thao tác tạo không xen vào đợt nhập đã xác nhận.
     */
    public Profile create(String rawId, Map<String, String> rawValues) {
        var externalId = ProfileValues.externalId(rawId);
        var profileId = ProfileValues.id(externalId);
        return manualWrite(
                work -> {
                    var fields = fields();
                    var patch = attributePatch(rawValues, fields);
                    index.ensureMapping(repository.fields(false));
                    if (index.find(profileId).isPresent()) {
                        throw duplicate();
                    }
                    var operation = "manual:" + UUID.randomUUID();
                    return profile(
                            write(work, profileId, externalId, operation, patch, fields, null),
                            fields);
                });
    }

    /** Cập nhật các thuộc tính đã gửi, giữ mã hồ sơ và các thuộc tính không có trong yêu cầu. */
    public Profile update(String id, Map<String, String> rawValues) {
        return manualWrite(
                work -> {
                    var activeFields = fields();
                    var allFields = repository.fields(false);
                    var patch = attributePatch(rawValues, activeFields);
                    index.ensureMapping(allFields);
                    var previous =
                            index.find(id).orElseThrow(ProfileImportRepositoryPort.Missing::new);
                    var operation = "manual:" + UUID.randomUUID();
                    return profile(
                            write(
                                    work,
                                    id,
                                    previous.externalId(),
                                    operation,
                                    patch,
                                    activeFields,
                                    previous),
                            allFields);
                });
    }

    /** Xóa tài liệu hồ sơ khỏi ES mà không xen vào đợt nhập chưa hoàn tất. */
    public void delete(String id) {
        manualWrite(
                work -> {
                    index.ensureMapping(repository.fields(false));
                    var previous =
                            index.find(id).orElseThrow(ProfileImportRepositoryPort.Missing::new);
                    requireLock(work);
                    if (!index.delete(previous)) {
                        throw changed();
                    }
                    return true;
                });
    }

    private <T> T manualWrite(Function<Work, T> action) {
        return repository
                .locked(
                        work -> {
                            if (work.oldestConfirmed().isPresent()) {
                                throw busy();
                            }
                            return action.apply(work);
                        })
                .orElseThrow(ProfileService::busy);
    }

    private Map<String, Object> attributePatch(
            Map<String, String> rawValues, List<CdpField> fields) {
        if (rawValues == null) {
            throw new Invalid("attributes", "Cần gửi thuộc tính hồ sơ.");
        }
        for (String code : rawValues.keySet()) {
            if (fields.stream().noneMatch(field -> field.code().equals(code))) {
                throw new Invalid(code, "Thuộc tính không có trong CDPField.");
            }
        }
        return ProfileValues.patch(rawValues, fields);
    }

    /** Đọc một trang theo ID tài liệu ES cho hợp đồng danh sách dùng cursor cũ. */
    public Page list(String after, int limit) {
        var fields = repository.fields(false);
        index.ensureMapping(fields);
        return page(index.list(after, limit + 1), fields, limit);
    }

    /** Tìm trên toàn bộ chỉ mục theo từ khóa và thông tin liên hệ, phân trang theo mã hồ sơ đã sắp xếp. */
    public Page search(
            String text,
            ProfileIndexPort.ContactFilter contact,
            ProfileIndexPort.Sort sort,
            String after,
            int limit) {
        var fields = repository.fields(false);
        index.ensureMapping(fields);
        var documents = index.search(text, contact, sort, fields, after, limit + 1);
        var items =
                documents.stream().limit(limit).map(document -> profile(document, fields)).toList();
        return new Page(items, documents.size() > limit ? items.getLast().externalId() : null);
    }

    /** Tìm kèm điều kiện thuộc tính theo cùng quy tắc với Segment, trả thêm tổng số hồ sơ khớp. */
    public SearchPage find(SearchQuery query) {
        var limit = query.limit() == null ? 25 : query.limit();
        if (limit < 1 || limit > 100) {
            throw new Invalid("limit", "limit cần nằm trong khoảng 1–100.");
        }
        var text = query.q() == null ? "" : query.q().strip();
        if (text.length() > 255) {
            throw new Invalid("q", "Từ khóa tối đa 255 ký tự.");
        }
        if (query.after() != null && (query.after().isBlank() || query.after().length() > 255)) {
            throw new Invalid("after", "Cursor không hợp lệ.");
        }
        ProfileIndexPort.Filter attributes = null;
        if (query.expression() != null) {
            var encoded =
                    ProfileConditionValidator.encode(
                            query.expression(),
                            () ->
                                    fields().stream()
                                            .collect(
                                                    Collectors.toMap(
                                                            CdpField::id, field -> field)));
            attributes = new ProfileIndexPort.Filter(query.expression().mode(), encoded);
        }
        var fields = repository.fields(false);
        index.ensureMapping(fields);
        var result =
                index.find(
                        text,
                        query.contact() == null
                                ? ProfileIndexPort.ContactFilter.ALL
                                : query.contact(),
                        query.sort() == null ? ProfileIndexPort.Sort.EXTERNAL_ASC : query.sort(),
                        attributes,
                        fields,
                        query.after(),
                        limit + 1);
        var items =
                result.documents().stream()
                        .limit(limit)
                        .map(document -> profile(document, fields))
                        .toList();
        return new SearchPage(
                items,
                result.documents().size() > limit ? items.getLast().externalId() : null,
                result.total());
    }

    /** Xóa nhiều hồ sơ trong một lần giữ khóa. Hồ sơ không còn tồn tại được bỏ qua. */
    public int deleteAll(List<String> ids) {
        if (ids == null || ids.isEmpty() || ids.size() > 100) {
            throw new Invalid("ids", "Chọn từ 1 đến 100 hồ sơ.");
        }
        if (ids.stream().anyMatch(id -> id == null || !id.matches("[a-f0-9]{64}"))) {
            throw new Invalid("ids", "ID hồ sơ không hợp lệ.");
        }
        return manualWrite(
                work -> {
                    index.ensureMapping(repository.fields(false));
                    var deleted = 0;
                    for (var id : ids) {
                        var previous = index.find(id).orElse(null);
                        if (previous == null) {
                            continue;
                        }
                        requireLock(work);
                        if (!index.delete(previous)) {
                            throw changed();
                        }
                        deleted++;
                    }
                    return deleted;
                });
    }

    /** Chạy các điều kiện Segment đã được chuyển sang kiểu dữ liệu của ES. */
    public Page match(
            SegmentFilter.Mode mode,
            List<SegmentFilter.EncodedCondition> conditions,
            String after,
            int limit) {
        var fields = repository.fields(false);
        index.ensureMapping(fields);
        return page(index.match(mode, conditions, after, limit + 1), fields, limit);
    }

    /** Đếm toàn bộ hồ sơ khớp điều kiện. */
    public long count(SegmentFilter.Mode mode, List<SegmentFilter.EncodedCondition> conditions) {
        index.ensureMapping(repository.fields(false));
        return index.matchAny(List.of(new ProfileIndexPort.Filter(mode, conditions)), null, 1)
                .total();
    }

    /** Đổi tên hiển thị và cờ bắt buộc. Mã và kiểu được giữ vì dữ liệu ES phụ thuộc vào chúng. */
    public CdpField updateField(long id, String label, boolean required) {
        if (label == null || label.isBlank() || label.strip().length() > 120) {
            throw new Invalid("label", "Tên field cần từ 1 đến 120 ký tự.");
        }
        return manualWrite(
                work -> {
                    var field = activeField(id);
                    if (field.code().equals("full_name") && !required) {
                        throw new Invalid("required", "Họ tên luôn là thuộc tính bắt buộc.");
                    }
                    if (required && !field.required()) {
                        index.ensureMapping(repository.fields(false));
                        if (!index.list(null, 1).isEmpty()) {
                            throw new Conflict("Chỉ đặt bắt buộc khi kho hồ sơ đang trống.");
                        }
                    }
                    repository.updateField(id, label.strip(), required);
                    return activeField(id);
                });
    }

    /** Ngừng dùng thuộc tính không còn được tham chiếu. Giá trị đã lưu trong ES được giữ. */
    public void removeField(long id) {
        manualWrite(
                work -> {
                    if (List.of("full_name", "email", "phone").contains(activeField(id).code())) {
                        throw new Conflict("Không thể xóa thuộc tính hệ thống.");
                    }
                    ResourceUsage.requireUnused(usage.field(id));
                    repository.deactivateField(id);
                    return true;
                });
    }

    private CdpField activeField(long id) {
        return fields().stream()
                .filter(field -> field.id() == id)
                .findFirst()
                .orElseThrow(ProfileImportRepositoryPort.Missing::new);
    }

    /** Dùng phần tử đọc dư để biết có trang sau. Cursor là ID của hồ sơ cuối được trả. */
    private Page page(List<Document> documents, List<CdpField> fields, int limit) {
        var items =
                documents.stream().limit(limit).map(document -> profile(document, fields)).toList();
        return new Page(items, documents.size() > limit ? items.getLast().id() : null);
    }

    /** Đọc hồ sơ theo ID tài liệu và chuyển thuộc tính về tên mã, kiểu dữ liệu của API. */
    public Profile get(String id) {
        index.ensureMapping(repository.fields(false));
        return index.find(id)
                .map(document -> profile(document, repository.fields(false)))
                .orElseThrow(ProfileImportRepositoryPort.Missing::new);
    }

    /** Đọc nhiều hồ sơ theo ID. Hồ sơ đã xóa thì vắng trong kết quả. */
    public Map<String, Profile> getAll(Collection<String> ids) {
        var fields = repository.fields(false);
        return index.findAll(ids).stream()
                .map(document -> profile(document, fields))
                .collect(Collectors.toMap(Profile::id, Function.identity()));
    }

    /** Ghi bản cập nhật từ dòng CSV với dấu thao tác riêng cho lần đối soát sau. */
    void importRow(
            Work work,
            String id,
            String externalId,
            String operation,
            Map<String, Object> patch,
            List<CdpField> fields,
            Document previous) {
        write(work, id, externalId, operation, patch, fields, previous);
    }

    /**
     * Gộp dữ liệu mới với hồ sơ hiện có. Thuộc tính vắng trong bản cập nhật giữ giá trị cũ, còn null xóa thuộc tính.
     * Kiểm tra trường bắt buộc sau khi gộp và xác nhận còn giữ khóa trước khi ghi có điều kiện vào ES.
     */
    private Document write(
            Work work,
            String id,
            String externalId,
            String operation,
            Map<String, Object> patch,
            List<CdpField> fields,
            Document previous) {
        if (previous != null && !previous.externalId().equals(externalId)) {
            throw new Invalid("external_id", "Mã hồ sơ không khớp định danh Elasticsearch.");
        }
        Map<String, Object> merged = new LinkedHashMap<>();
        if (previous != null) {
            merged.putAll(previous.attributes());
        }
        patch.forEach(
                (field, value) -> {
                    if (value == null) {
                        merged.remove(field);
                    } else {
                        merged.put(field, value);
                    }
                });
        ProfileValues.requireFields(merged, fields);
        var document = new Document(id, externalId, merged, operation, 0, 0);
        requireLock(work);
        if (!index.write(document, previous)) {
            if (operation.startsWith("manual:")) {
                throw previous == null ? duplicate() : changed();
            }
            throw new ProfileIndexPort.Unavailable(
                    "Cần đối soát phiên bản hồ sơ trước khi ghi tiếp.");
        }
        return document;
    }

    private static void requireLock(Work work) {
        if (!work.ownsLock()) {
            throw new ProfileIndexPort.Unavailable("Đã mất quyền xử lý hồ sơ.");
        }
    }

    private static Conflict changed() {
        return new Conflict("Hồ sơ đã thay đổi. Hãy tải lại và thử lại.");
    }

    private static Profile profile(Document document, List<CdpField> fields) {
        Map<String, Object> values = new LinkedHashMap<>();
        for (var field : fields) {
            var value = document.attributes().get(Long.toString(field.id()));
            if (value != null) {
                values.put(field.code(), ProfileValues.decode(field.type(), value));
            }
        }
        return new Profile(document.id(), document.externalId(), values);
    }

    static Conflict busy() {
        return new Conflict("Đang xử lý đợt nạp hồ sơ. Hãy thử lại sau khi đợt hoàn tất.");
    }

    private static Invalid duplicate() {
        return new Invalid("external_id", "Mã hồ sơ đã tồn tại.");
    }

    public record Profile(String id, String externalId, Map<String, Object> attributes) {}

    public record Page(List<Profile> items, String nextCursor) {}

    public record SearchQuery(
            String q,
            ProfileIndexPort.ContactFilter contact,
            ProfileIndexPort.Sort sort,
            SegmentFilter expression,
            String after,
            Integer limit) {}

    public record SearchPage(List<Profile> items, String nextCursor, long total) {}

    public static class Conflict extends RuntimeException {
        public Conflict(String message) {
            super(message);
        }
    }
}
