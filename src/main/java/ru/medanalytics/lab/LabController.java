package ru.medanalytics.lab;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/lab")
@RequiredArgsConstructor
@Validated
public class LabController {
    private final LabService service;

    @GetMapping("/departments")
    public List<JsonNode> departments() {
        return service.departments();
    }

    @PostMapping("/departments")
    @ResponseStatus(HttpStatus.CREATED)
    public JsonNode createDepartment(@Valid @RequestBody LabApi.DepartmentWrite request) {
        return service.createDepartment(request);
    }

    @PutMapping("/employees/{userId}/department")
    public JsonNode assignEmployee(
            @PathVariable @Positive long userId,
            @Valid @RequestBody LabApi.MembershipWrite request
    ) {
        return service.assignEmployee(userId, request);
    }

    @GetMapping("/items")
    public List<JsonNode> items(
            @RequestParam LabApi.ItemKind kind,
            @RequestParam(defaultValue = "false") boolean includeInactive
    ) {
        return service.items(kind, includeInactive);
    }

    @PostMapping("/items")
    @ResponseStatus(HttpStatus.CREATED)
    public JsonNode createItem(@Valid @RequestBody LabApi.ItemWrite request) {
        return service.createItem(request);
    }

    @PutMapping("/items/{id}/active")
    public JsonNode setItemActive(@PathVariable @Positive long id,
                                  @RequestParam boolean active) {
        return service.setItemActive(id, active);
    }

    @GetMapping("/templates")
    public List<JsonNode> templates() {
        return service.templates();
    }

    @PostMapping("/templates")
    @ResponseStatus(HttpStatus.CREATED)
    public JsonNode createTemplate(@Valid @RequestBody LabApi.TemplateWrite request) {
        return service.createTemplate(request);
    }

    @PutMapping("/templates/{id}")
    public JsonNode updateTemplate(@PathVariable @Positive long id,
                                   @Valid @RequestBody LabApi.TemplateWrite request) {
        return service.updateTemplate(id, request);
    }

    @DeleteMapping("/templates/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void archiveTemplate(@PathVariable @Positive long id,
                                @RequestParam @PositiveOrZero long version) {
        service.archiveTemplate(id, version);
    }

    @GetMapping("/patients")
    public List<JsonNode> patients(
            @RequestParam @Size(max = 200) String q,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        return service.patients(q, page, size);
    }

    @PostMapping("/patients")
    @ResponseStatus(HttpStatus.CREATED)
    public JsonNode createPatient(@Valid @RequestBody LabApi.PatientWrite request) {
        return service.createPatient(request);
    }

    @GetMapping("/studies")
    public List<JsonNode> studies(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        return service.studies(page, size);
    }

    @GetMapping("/studies/{id}")
    public JsonNode study(@PathVariable @Positive long id) {
        return service.study(id);
    }

    @PostMapping("/studies")
    @ResponseStatus(HttpStatus.CREATED)
    public JsonNode createStudy(@Valid @RequestBody LabApi.StudyCreate request) {
        return service.createStudy(request);
    }

    @PostMapping("/studies/{id}/complete")
    public JsonNode completeStudy(@PathVariable @Positive long id,
                                  @Valid @RequestBody LabApi.StudyComplete request) {
        return service.completeStudy(id, request);
    }

    @GetMapping("/statistics")
    public List<JsonNode> statistics(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate to,
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer quarter
    ) {
        return service.statistics(from, to, year, quarter);
    }
}