package ru.medanalytics.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import ru.medanalytics.dto.Api;
import ru.medanalytics.service.WorkloadService;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Validated
public class WorkloadController {

    private final WorkloadService service;

    @PostMapping("/shifts")
    @ResponseStatus(HttpStatus.CREATED)
    public Api.ShiftView open() {
        return service.open();
    }

    @GetMapping("/shifts")
    public Api.PageView<Api.ShiftView> list(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        return service.list(PageRequest.of(page, size));
    }

    @PostMapping("/shifts/{id}/close")
    public Api.ShiftView close(@PathVariable @Positive Long id) {
        return service.close(id);
    }

    @GetMapping("/shifts/{id}/entries")
    public List<Api.EntryView> entries(
            @PathVariable @Positive Long id
    ) {
        return service.entries(id);
    }

    @PostMapping("/shifts/{id}/entries")
    @ResponseStatus(HttpStatus.CREATED)
    public Api.EntryView add(
            @PathVariable @Positive Long id,
            @Valid @RequestBody Api.EntryCreate request
    ) {
        return service.add(id, request);
    }

    @PutMapping("/entries/{id}")
    public Api.EntryView update(
            @PathVariable @Positive Long id,
            @Valid @RequestBody Api.EntryUpdate request
    ) {
        return service.update(id, request);
    }

    @DeleteMapping("/entries/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @PathVariable @Positive Long id,
            @RequestParam @PositiveOrZero Long version
    ) {
        service.delete(id, version);
    }
}