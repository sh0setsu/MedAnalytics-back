package ru.medanalytics.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import ru.medanalytics.dto.Api;
import ru.medanalytics.service.UserOperations;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
@Validated
public class UserController {

    private final UserOperations service;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Api.UserView create(
            @Valid @RequestBody Api.UserCreate request
    ) {
        return service.create(request);
    }

    @GetMapping("/{id}")
    public Api.UserView get(@PathVariable @Positive Long id) {
        return service.get(id);
    }

    @GetMapping
    public Api.PageView<Api.UserView> list(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        return service.list(
                PageRequest.of(page, size, Sort.by("id"))
        );
    }

    @PutMapping("/{id}")
    public Api.UserView update(
            @PathVariable @Positive Long id,
            @Valid @RequestBody Api.UserUpdate request
    ) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivate(@PathVariable @Positive Long id) {
        service.deactivate(id);
    }

    @PutMapping("/{id}/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void password(
            @PathVariable @Positive Long id,
            @Valid @RequestBody Api.PasswordChange request
    ) {
        service.changePassword(id, request);
    }
}