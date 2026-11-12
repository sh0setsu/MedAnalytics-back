package ru.medanalytics.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import ru.medanalytics.dto.Api;
import ru.medanalytics.service.CatalogService;

@RestController
@RequestMapping("/api/v1/catalog")
@RequiredArgsConstructor
@Validated
public class CatalogController {

    private final CatalogService service;

    @GetMapping
    public Api.PageView<Api.CatalogView> list(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        return service.list(
                PageRequest.of(page, size, Sort.by("code"))
        );
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Api.CatalogView create(
            @Valid @RequestBody Api.CatalogWrite request
    ) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    public Api.CatalogView update(
            @PathVariable @Positive Long id,
            @Valid @RequestBody Api.CatalogWrite request
    ) {
        return service.update(id, request);
    }
}