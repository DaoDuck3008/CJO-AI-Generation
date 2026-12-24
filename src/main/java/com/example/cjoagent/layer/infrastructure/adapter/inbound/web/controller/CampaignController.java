package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller;

import java.net.URI;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.cjoagent.layer.application.exception.JourneyRequestException;
import com.example.cjoagent.layer.application.port.outbound.JourneyRepositoryPort.PublicationFilter;
import com.example.cjoagent.layer.application.port.outbound.JourneyRepositoryPort.Sort;
import com.example.cjoagent.layer.application.service.CampaignService;
import com.example.cjoagent.layer.application.service.JourneyDraftService;
import com.example.cjoagent.layer.domain.model.Campaign;
import com.example.cjoagent.layer.domain.model.Journey;
import com.example.cjoagent.layer.domain.model.PageQuery.Direction;
import com.example.cjoagent.layer.domain.model.PageResult;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.dto.request.CampaignRequest;
import com.example.cjoagent.layer.infrastructure.adapter.inbound.web.support.PageParameters;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/campaigns")
@RequiredArgsConstructor
public class CampaignController {
    private final CampaignService campaigns;
    private final JourneyDraftService journeys;

    /** Tìm Campaign theo tên, sắp xếp và phân trang trên server. */
    @GetMapping
    public PageResult<Campaign> list(
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(defaultValue = "name_asc") String sort) {
        var direction =
                switch (sort) {
                    case "name_asc" -> Direction.ASC;
                    case "name_desc" -> Direction.DESC;
                    default ->
                            throw JourneyRequestException.invalid(
                                    "sort", "Chọn name_asc hoặc name_desc.");
                };
        return campaigns.list(PageParameters.parse(q, page, pageSize, direction));
    }

    /** Tạo một Campaign độc lập với wizard Journey. */
    @PostMapping
    public ResponseEntity<Campaign> create(@RequestBody CampaignRequest input) {
        var campaign = campaigns.create(input.name());
        return ResponseEntity.created(URI.create("/api/v1/campaigns/" + campaign.id()))
                .body(campaign);
    }

    /** Đọc một Campaign theo ID. */
    @GetMapping("/{id}")
    public Campaign get(@PathVariable UUID id) {
        return campaigns.get(id);
    }

    /** Đổi tên Campaign. */
    @PutMapping("/{id}")
    public Campaign update(@PathVariable UUID id, @RequestBody CampaignRequest input) {
        return campaigns.update(id, input.name());
    }

    /** Liệt kê Journey trong một Campaign và lọc theo cấu hình đã phát hành. */
    @GetMapping("/{id}/journeys")
    public PageResult<Journey> listJourneys(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "") String q,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(defaultValue = "updated_desc") String sort,
            @RequestParam(required = false) Boolean published) {
        var direction =
                switch (sort) {
                    case "name_asc" -> Direction.ASC;
                    case "name_desc", "updated_desc" -> Direction.DESC;
                    default ->
                            throw JourneyRequestException.invalid(
                                    "sort", "Chọn updated_desc, name_asc hoặc name_desc.");
                };
        var sortColumn = "updated_desc".equals(sort) ? Sort.UPDATED_AT : Sort.NAME;
        var filter =
                published == null
                        ? PublicationFilter.ALL
                        : published ? PublicationFilter.PUBLISHED : PublicationFilter.DRAFT;
        return journeys.listByCampaign(
                id, PageParameters.parse(q, page, pageSize, direction), sortColumn, filter);
    }
}
