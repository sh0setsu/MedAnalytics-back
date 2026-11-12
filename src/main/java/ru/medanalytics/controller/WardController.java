package ru.medanalytics.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import ru.medanalytics.dto.Api;
import ru.medanalytics.service.WardService;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/ward-statistics")
@RequiredArgsConstructor
@Validated
public class WardController {

    private final WardService service;

    @GetMapping
    public List<Api.WardView> list(
            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate from,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate to
    ) {
        return service.list(from, to);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Api.WardView create(
            @Valid @RequestBody Api.WardWrite request
    ) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    public Api.WardView update(
            @PathVariable @Positive Long id,
            @Valid @RequestBody Api.WardWrite request
    ) {
        return service.update(id, request);
    }
}