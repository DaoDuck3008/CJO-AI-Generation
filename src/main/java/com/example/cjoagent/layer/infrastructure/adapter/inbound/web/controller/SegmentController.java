package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller;

import com.example.cjoagent.layer.application.service.ProfileService;
import com.example.cjoagent.layer.application.service.SegmentService;
import com.example.cjoagent.layer.domain.model.SegmentFilter;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/segments")
@RequiredArgsConstructor
public class SegmentController {
    private final SegmentService segments;

    @GetMapping
    public List<SegmentService.Segment> list() {
        return segments.list();
    }

    @GetMapping("/{id}")
    public SegmentService.Segment get(@PathVariable long id) {
        return segments.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SegmentService.Segment create(@RequestBody SegmentService.Draft draft) {
        var saved = segments.save(null, draft);
        LocalOperationLog.completed("create", "segment", saved.id());
        return saved;
    }

    @PutMapping("/{id}")
    public SegmentService.Segment update(@PathVariable long id, @RequestBody SegmentService.Draft draft) {
        var saved = segments.save(id, draft);
        LocalOperationLog.completed("update", "segment", saved.id());
        return saved;
    }

    @PostMapping("/preview")
    public ProfileService.Page preview(@RequestBody SegmentFilter expression,
            @RequestParam(required = false) String after, @RequestParam(defaultValue = "25") int limit) {
        return segments.preview(expression, after, limit);
    }
}
