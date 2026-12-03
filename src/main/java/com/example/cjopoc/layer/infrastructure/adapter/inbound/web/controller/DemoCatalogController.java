package com.example.cjopoc.layer.infrastructure.adapter.inbound.web.controller;

import com.example.cjopoc.layer.application.port.inbound.ReadDemoCatalogUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/demo/catalog")
@RequiredArgsConstructor
public class DemoCatalogController {
    private final ReadDemoCatalogUseCase catalog;

    @GetMapping
    public ReadDemoCatalogUseCase.Catalog read() {
        return catalog.read();
    }
}
