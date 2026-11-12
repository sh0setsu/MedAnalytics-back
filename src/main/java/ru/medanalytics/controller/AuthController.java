package ru.medanalytics.controller;

import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import ru.medanalytics.dto.Api;
import ru.medanalytics.service.AuthService;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService service;

    @PostMapping("/login")
    @SecurityRequirements
    public Api.TokenResponse login(@Valid @RequestBody Api.Login request) {
        return service.login(request);
    }

    @GetMapping("/me")
    public Api.UserView me() {
        return service.me();
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout() {
        service.logout();
    }
}