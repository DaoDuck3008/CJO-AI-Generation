package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.example.cjoagent.layer.application.port.outbound.ProfileImportRepositoryPort;
import com.example.cjoagent.layer.application.port.outbound.ProfileIndexPort.ContactFilter;
import com.example.cjoagent.layer.application.port.outbound.ProfileIndexPort.Sort;
import com.example.cjoagent.layer.application.service.JourneyRunQueryService;
import com.example.cjoagent.layer.application.service.ProfileImportService;
import com.example.cjoagent.layer.application.service.ProfileService;
import com.example.cjoagent.layer.domain.model.CdpField;
import com.example.cjoagent.layer.domain.model.ProfileValues.Invalid;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request.CreateFieldRequest;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request.CreateProfileRequest;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request.DeleteProfilesRequest;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request.UpdateFieldRequest;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request.UpdateProfileRequest;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.response.DeletedProfilesResponse;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.support.LocalOperationLog;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/profiles")
@RequiredArgsConstructor
public class ProfileController {
    private final ProfileService profiles;
    private final ProfileImportService imports;
    private final JourneyRunQueryService runs;

    /**
     * Liệt kê hoặc tìm hồ sơ theo bộ lọc và thứ tự yêu cầu.
     * Dùng {@code nextCursor} của trang trước làm {@code after} với cùng bộ lọc và thứ tự.
     * Cursor của danh sách mặc định là ID hồ sơ, còn cursor tìm kiếm là mã hồ sơ.
     */
    @GetMapping
    public ProfileService.Page list(
            @RequestParam(required = false) String after,
            @RequestParam(defaultValue = "25") int limit,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) ContactFilter contact,
            @RequestParam(required = false) Sort sort) {
        if (limit < 1 || limit > 100) {
            throw new Invalid("limit", "limit cần nằm trong khoảng 1–100.");
        }
        if (q == null && contact == null && sort == null) {
            return profiles.list(after == null ? null : profileId(after), limit);
        }
        var text = q == null ? "" : q.strip();
        if (text.length() > 255) {
            throw new Invalid("q", "Từ khóa tối đa 255 ký tự.");
        }
        if (after != null && (after.isBlank() || after.length() > 255)) {
            throw new Invalid("after", "Cursor không hợp lệ.");
        }
        return profiles.search(
                text,
                contact == null ? ContactFilter.ALL : contact,
                sort == null ? Sort.EXTERNAL_ASC : sort,
                after,
                limit);
    }

    /** Tìm hồ sơ kèm điều kiện thuộc tính, trả tổng số khớp. */
    @PostMapping("/search")
    public ProfileService.SearchPage search(@RequestBody ProfileService.SearchQuery query) {
        return profiles.find(query);
    }

    /** Xóa nhiều hồ sơ đã chọn. */
    @PostMapping("/delete")
    public DeletedProfilesResponse deleteAll(@RequestBody DeleteProfilesRequest input) {
        var deleted = profiles.deleteAll(input.ids());
        LocalOperationLog.completed("delete_many", "profile", deleted);
        return new DeletedProfilesResponse(deleted);
    }

    /** Liệt kê các lượt Journey đã ghi nhận của một hồ sơ. */
    @GetMapping("/{id}/journeys")
    public List<Map<String, Object>> journeys(@PathVariable String id) {
        return runs.history(profileId(id));
    }

    /** Đọc chi tiết theo ID hồ sơ dạng SHA-256 trong Elasticsearch. */
    @GetMapping("/{id}")
    public ProfileService.Profile detail(@PathVariable String id) {
        return profiles.get(profileId(id));
    }

    /** Tạo hồ sơ thủ công từ mã ngoài và dữ liệu thuộc tính, trả HTTP 201 khi đã lưu. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProfileService.Profile create(@RequestBody CreateProfileRequest request) {
        var result = profiles.create(request.externalId(), request.attributes());
        LocalOperationLog.completed("create", "profile", result.id());
        return result;
    }

    /** Cập nhật các thuộc tính được gửi theo ID hồ sơ hiện có. */
    @PatchMapping("/{id}")
    public ProfileService.Profile update(
            @PathVariable String id, @RequestBody UpdateProfileRequest request) {
        var result = profiles.update(profileId(id), request.attributes());
        LocalOperationLog.completed("update", "profile", result.id());
        return result;
    }

    /** Xóa vĩnh viễn tài liệu hồ sơ khỏi chỉ mục đang phục vụ. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable String id) {
        var validatedId = profileId(id);
        profiles.delete(validatedId);
        LocalOperationLog.completed("delete", "profile", validatedId);
    }

    /** Trả danh mục thuộc tính đang dùng cho biểu mẫu và bộ lọc. */
    @GetMapping("/fields")
    public List<CdpField> fields() {
        return profiles.fields();
    }

    /** Thêm định nghĩa thuộc tính và trả lại ID do MySQL cấp. */
    @PostMapping("/fields")
    @ResponseStatus(HttpStatus.CREATED)
    public CdpField addField(@RequestBody CreateFieldRequest request) {
        var field =
                profiles.addField(
                        request.code(), request.label(), request.type(), request.required());
        LocalOperationLog.completed("create", "cdp_field", field.id());
        return field;
    }

    /** Trả một trang lịch sử đợt nhập cùng tổng số đợt. */
    @GetMapping("/imports")
    public ProfileImportService.History imports(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return imports.history(page, size);
    }

    /** Nhận CSV và trả đợt ở trạng thái xem trước để người dùng kiểm tra lỗi trước khi xác nhận. */
    @PostMapping(path = "/imports", consumes = "multipart/form-data")
    @ResponseStatus(HttpStatus.CREATED)
    public ProfileImportRepositoryPort.Batch upload(@RequestPart("file") MultipartFile upload)
            throws IOException {
        try (var stream = upload.getInputStream()) {
            var batch = imports.upload(stream, upload.getOriginalFilename());
            LocalOperationLog.completed("preview", "profile_import", batch.id());
            return batch;
        }
    }

    /** Trả CSV mẫu UTF-8 dưới dạng tệp đính kèm để thử luồng tải lên. */
    @GetMapping("/imports/example")
    public ResponseEntity<Resource> example() {
        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=profile-import-example.csv")
                .header("Content-Type", "text/csv; charset=UTF-8")
                .body(new ClassPathResource("sample-data/profile-import-example.csv"));
    }

    /** Yêu cầu nạp bộ hồ sơ mẫu theo phiên bản hiện hành, trả HTTP 202 để theo dõi tiến độ. */
    @PostMapping("/imports/seed")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ProfileImportRepositoryPort.Batch seed() {
        var batch = imports.seed();
        LocalOperationLog.completed("request_seed", "profile_import", batch.id());
        return batch;
    }

    /** Đọc trạng thái và thông tin ánh xạ cột của đợt nhập theo UUID. */
    @GetMapping("/imports/{id}")
    public ProfileImportRepositoryPort.Batch getImport(@PathVariable UUID id) {
        return imports.get(id);
    }

    /** Trả trang dữ liệu xem trước hoặc kết quả nhập. Cursor là số dòng cuối của trang trước. */
    @GetMapping("/imports/{id}/rows")
    public ProfileImportService.Rows rows(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "0") int after,
            @RequestParam(required = false) String status) {
        return imports.rows(id, after, status);
    }

    /** Tải danh sách dòng lỗi của đợt nhập. */
    @GetMapping("/imports/{id}/errors.csv")
    public ResponseEntity<String> errors(@PathVariable UUID id) {
        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=import-errors.csv")
                .header("Content-Type", "text/csv; charset=UTF-8")
                .body(imports.errorReport(id));
    }

    /** Đổi tên hiển thị và cờ bắt buộc của thuộc tính. */
    @PutMapping("/fields/{fieldId}")
    public CdpField updateField(@PathVariable long fieldId, @RequestBody UpdateFieldRequest input) {
        var field = profiles.updateField(fieldId, input.label(), input.required());
        LocalOperationLog.completed("update", "cdp_field", fieldId);
        return field;
    }

    /** Ngừng dùng một thuộc tính chưa được tham chiếu. */
    @DeleteMapping("/fields/{fieldId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeField(@PathVariable long fieldId) {
        profiles.removeField(fieldId);
        LocalOperationLog.completed("delete", "cdp_field", fieldId);
    }

    /** Đưa đợt đã xem trước vào hàng đợi, trả HTTP 202 trước khi worker nhập hồ sơ. */
    @PostMapping("/imports/{id}/confirm")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ProfileImportRepositoryPort.Batch confirm(@PathVariable UUID id) {
        var batch = imports.confirm(id);
        LocalOperationLog.completed("request_import_confirmation", "profile_import", batch.id());
        return batch;
    }

    private static String profileId(String value) {
        if (!value.matches("[a-f0-9]{64}")) {
            throw new Invalid("id", "ID hồ sơ không hợp lệ.");
        }
        return value;
    }
}
