package ru.medanalytics.account;

import jakarta.validation.constraints.*;
import ru.medanalytics.domain.Role;

public final class AccountApi {
    private AccountApi() {}

    public record Register(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 200) String fullName,
            @NotBlank @Size(min = 12, max = 72)
            @Pattern(regexp = "[\\x20-\\x7E]+") String password
    ) {}

    public record RegisterResponse(String email, String message) {}
    public record EmailRequest(@NotBlank @Email @Size(max = 254) String email) {}
    public record Verify(@NotBlank @Size(max = 128) String token) {}
    public record Verified(String email, boolean verified) {}

    public record UpdateProfile(
            @NotBlank @Size(max = 200) String fullName,
            @NotBlank @Email @Size(max = 254) String email
    ) {}

    public record Language(
            @NotBlank @Pattern(regexp = "ru|be|en") String language
    ) {}

    public record Profile(
            Long id, String email, String fullName, Role role, boolean active,
            boolean emailVerified, String pendingEmail, boolean hasAvatar,
            String avatarUrl, String language, long version
    ) {}

    public record Avatar(boolean hasAvatar, String avatarUrl) {}
}