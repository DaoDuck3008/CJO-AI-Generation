package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import com.example.cjoagent.layer.application.service.ProfileService;
import com.example.cjoagent.layer.application.service.SegmentService;
import com.example.cjoagent.layer.application.support.ResourceUsage;
import com.example.cjoagent.layer.domain.model.SegmentFilter;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.response.SegmentCountResponse;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.support.LocalOperationLog;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/segments")
@RequiredArgsConstructor
public class SegmentController {
    private final SegmentService segments;
    private final ResourceUsage usage;

    /** Lấy các Segment đã lưu cùng biểu thức lọc hiện tại. */
    @GetMapping
    public List<SegmentService.Segment> list() {
        return segments.list();
    }

    /** Đọc một Segment theo ID số để mở biểu mẫu chỉnh sửa hoặc chọn trong hành trình. */
    @GetMapping("/{id}")
    public SegmentService.Segment get(@PathVariable long id) {
        return segments.get(id);
    }

    /** Tạo Segment từ tên và biểu thức lọc đã kiểm tra, trả HTTP 201. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SegmentService.Segment create(@RequestBody SegmentService.Draft draft) {
        var saved = segments.save(null, draft);
        LocalOperationLog.completed("create", "segment", saved.id());
        return saved;
    }

    /** Lưu tên và biểu thức mới cho Segment, giữ nguyên ID. */
    @PutMapping("/{id}")
    public SegmentService.Segment update(
            @PathVariable long id, @RequestBody SegmentService.Draft draft) {
        var saved = segments.save(id, draft);
        LocalOperationLog.completed("update", "segment", saved.id());
        return saved;
    }

    /** Liệt kê nơi đang dùng Segment. */
    @GetMapping("/{id}/usages")
    public List<String> usages(@PathVariable long id) {
        segments.get(id);
        return usage.segment(id);
    }

    /** Xóa Segment chưa được Journey nào chọn. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id) {
        segments.delete(id);
        LocalOperationLog.completed("delete", "segment", id);
    }

    /** Đếm hồ sơ khớp biểu thức truyền vào. */
    @PostMapping("/preview/count")
    public SegmentCountResponse count(@RequestBody SegmentFilter expression) {
        return new SegmentCountResponse(segments.count(expression));
    }

    /** Truy vấn hồ sơ khớp với biểu thức truyền vào, dùng ID hồ sơ làm cursor phân trang. */
    @PostMapping("/preview")
    public ProfileService.Page preview(
            @RequestBody SegmentFilter expression,
            @RequestParam(required = false) String after,
            @RequestParam(defaultValue = "25") int limit) {
        return segments.preview(expression, after, limit);
    }
}
