package ru.medanalytics.dto;

import jakarta.validation.constraints.*;
import ru.medanalytics.domain.*;

import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.Map;

public final class Api {

    private Api() {
    }

    public record Login(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 72) String password
    ) {}

    public record UserCreate(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 200) String fullName,
            @NotBlank @Size(min = 12, max = 72)
            @Pattern(regexp = "[\\x20-\\x7E]+",
                    message = "Пароль должен содержать печатные ASCII-символы")
            String password,
            @NotNull Role role
    ) {}

    public record UserUpdate(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 200) String fullName,
            @NotNull Role role,
            @NotNull Boolean active,
            @NotNull @PositiveOrZero Long version
    ) {}

    public record PasswordChange(
            @NotBlank @Size(min = 12, max = 72)
            @Pattern(regexp = "[\\x20-\\x7E]+",
                    message = "Пароль должен содержать печатные ASCII-символы")
            String password
    ) {}

    public record UserView(
            Long id,
            String email,
            String fullName,
            Role role,
            boolean active,
            long version
    ) {}

    public record TokenResponse(
            String accessToken,
            String tokenType,
            long expiresIn,
            UserView user
    ) {}

    public record CatalogWrite(
            @NotBlank @Pattern(regexp = "[A-Z0-9_-]{1,40}") String code,
            @NotBlank @Size(max = 200) String name,
            @NotNull @DecimalMin("0.01")
            @Digits(integer = 10, fraction = 2) BigDecimal units,
            @NotNull Boolean active,
            @PositiveOrZero Long version
    ) {}

    public record CatalogView(
            Long id,
            String code,
            String name,
            BigDecimal units,
            boolean active,
            long version
    ) {}

    public record ShiftView(
            Long id,
            LocalDate date,
            Instant openedAt,
            Instant closedAt,
            long version
    ) {}

    public record EntryCreate(
            @NotNull @Positive Long catalogItemId,
            @NotNull @Min(1) @Max(100000) Integer quantity
    ) {}

    public record EntryUpdate(
            @NotNull @Min(1) @Max(100000) Integer quantity,
            @NotNull @PositiveOrZero Long version
    ) {}

    public record EntryView(
            Long id,
            Long shiftId,
            Long catalogItemId,
            String serviceCode,
            String serviceName,
            int quantity,
            BigDecimal unitValue,
            BigDecimal totalUnits,
            long version
    ) {}

    public record WardWrite(
            @NotNull LocalDate date,
            @NotBlank @Size(max = 120) String department,
            @NotNull @Min(0) @Max(10000000) Integer surgeryStudies,
            @NotNull @Min(0) @Max(10000000) Integer therapyStudies,
            @PositiveOrZero Long version
    ) {}

    public record WardView(
            Long id,
            LocalDate date,
            String department,
            int surgeryStudies,
            int therapyStudies,
            Long authorId,
            long version
    ) {}

    public record DailyReport(
            Long doctorId,
            LocalDate date,
            List<EntryView> entries,
            long totalQuantity,
            BigDecimal totalUnits
    ) {}

    public record WardReport(
            LocalDate from,
            LocalDate to,
            long surgeryStudies,
            long therapyStudies,
            long totalStudies,
            BigDecimal surgeryPercent,
            BigDecimal therapyPercent
    ) {}

    public record AuditView(
            Long id,
            Instant occurredAt,
            Long actorId,
            String action,
            String entityType,
            Long entityId
    ) {}

    public record PageView<T>(
            List<T> items,
            int page,
            int size,
            long totalElements,
            int totalPages
    ) {}

    public record ErrorResponse(
            Instant timestamp,
            int status,
            String code,
            String message,
            String path,
            Map<String, String> fields
    ) {}

    public static UserView user(User u) {
        return new UserView(
                u.getId(), u.getEmail(), u.getFullName(),
                u.getRole(), u.isActive(), u.getVersion()
        );
    }

    public static CatalogView catalog(CatalogItem c) {
        return new CatalogView(
                c.getId(), c.getCode(), c.getName(),
                c.getUnits(), c.isActive(), c.getVersion()
        );
    }

    public static ShiftView shift(WorkShift s) {
        return new ShiftView(
                s.getId(), s.getWorkDate(), s.getOpenedAt(),
                s.getClosedAt(), s.getVersion()
        );
    }

    public static EntryView entry(WorkEntry e) {
        return new EntryView(
                e.getId(), e.getShiftId(), e.getCatalogItemId(),
                e.getServiceCode(), e.getServiceName(),
                e.getQuantity(), e.getUnitValue(),
                e.totalUnits(), e.getVersion()
        );
    }

    public static WardView ward(WardStatistic w) {
        return new WardView(
                w.getId(), w.getStatisticDate(), w.getDepartment(),
                w.getSurgeryStudies(), w.getTherapyStudies(),
                w.getAuthorId(), w.getVersion()
        );
    }

    public static AuditView audit(AuditEvent a) {
        return new AuditView(
                a.getId(), a.getOccurredAt(), a.getActorId(),
                a.getAction(), a.getEntityType(), a.getEntityId()
        );
    }

    public static <T> PageView<T> page(
            org.springframework.data.domain.Page<T> p
    ) {
        return new PageView<>(
                p.getContent(), p.getNumber(), p.getSize(),
                p.getTotalElements(), p.getTotalPages()
        );
    }
}