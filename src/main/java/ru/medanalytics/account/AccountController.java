package ru.medanalytics.account;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;

import java.time.Duration;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Validated
public class AccountController {
    private final AccountService accounts;
    private final AvatarService avatars;

    @PostMapping("/auth/register")
    @SecurityRequirements
    @ResponseStatus(HttpStatus.CREATED)
    public AccountApi.RegisterResponse register(
            @Valid @RequestBody AccountApi.Register request
    ) {
        return accounts.register(request);
    }

    @PostMapping("/auth/verify-email")
    @SecurityRequirements
    public AccountApi.Verified verify(@Valid @RequestBody AccountApi.Verify request) {
        return accounts.verify(request.token());
    }

    @PostMapping("/auth/resend-verification")
    @SecurityRequirements
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resend(@Valid @RequestBody AccountApi.EmailRequest request) {
        accounts.resend(request.email());
    }

    @GetMapping("/users/me")
    public AccountApi.Profile me() {
        return accounts.me();
    }

    @PutMapping("/users/me")
    public AccountApi.Profile update(@Valid @RequestBody AccountApi.UpdateProfile request) {
        return accounts.update(request);
    }

    @PutMapping("/users/me/language")
    public ResponseEntity<Void> language(
            @Valid @RequestBody AccountApi.Language request,
            HttpServletRequest http
    ) {
        accounts.language(request.language());

        var cookie = ResponseCookie.from("lang", request.language())
                .path("/")
                .maxAge(Duration.ofDays(365))
                .sameSite("Lax")
                .secure(http.isSecure())
                .build();

        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookie.toString()).build();
    }

    @PostMapping(value = "/users/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public AccountApi.Avatar upload(@RequestPart("file") MultipartFile file) {
        return avatars.upload(file);
    }

    @GetMapping("/users/{id}/avatar")
    public ResponseEntity<byte[]> avatar(@PathVariable @Positive long id) {
        var image = avatars.get(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(image.contentType()))
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(image.data());
    }

    @DeleteMapping("/users/me/avatar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAvatar() {
        avatars.delete();
    }
}