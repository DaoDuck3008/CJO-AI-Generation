package com.example.cjoagent.layer.infrastructure.adapter.inbound.web.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.cjoagent.layer.application.port.inbound.ReadJourneyCatalogUseCase;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/v1/journey-catalog")
@RequiredArgsConstructor
public class JourneyCatalogController {
    private final ReadJourneyCatalogUseCase catalog;

    /** Trả danh mục campaign, prompt, Segment, thuộc tính và tài nguyên gửi dành cho luồng sinh bản nháp. */
    @GetMapping
    public ReadJourneyCatalogUseCase.Catalog readCatalog() {
        return catalog.readCatalog();
    }
}
