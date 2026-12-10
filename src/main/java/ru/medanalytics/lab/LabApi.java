package ru.medanalytics.lab;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public final class LabApi {
    private LabApi() {
    }

    public enum ItemKind { SUPPLY, EQUIPMENT }
    public enum ResultType { NUMBER, TEXT }

    public record DepartmentWrite(
            @NotBlank @Size(max = 120) String name
    ) {}

    public record MembershipWrite(
            @NotNull @Positive Long departmentId
    ) {}

    public record ItemWrite(
            @NotNull ItemKind kind,
            @NotBlank @Size(max = 160) String name
    ) {}

    public record PatientWrite(
            @NotBlank @Size(max = 200) String fullName,
            @NotBlank @Size(max = 300) String address,
            @NotBlank @Size(max = 40) String phone
    ) {}

    public record ResultField(
            @NotBlank @Pattern(regexp = "[a-z][a-z0-9_]{0,39}") String key,
            @NotBlank @Size(max = 100) String label,
            @NotNull ResultType type
    ) {}

    public record EquipmentUse(
            @NotNull @Positive Long equipmentId,
            @NotNull @DecimalMin("0.00")
            @Digits(integer = 9, fraction = 2) BigDecimal units
    ) {}

    public record TemplateWrite(
            @NotBlank @Size(max = 160) String name,
            @NotEmpty @Size(max = 50)
            List<@NotNull @Valid ResultField> fields,
            @NotNull @Size(max = 50)
            List<@NotNull @Positive Long> supplyIds,
            @NotNull @Size(max = 50)
            List<@NotNull @Valid EquipmentUse> equipment,
            @PositiveOrZero Long version
    ) {}

    public record StudyCreate(
            @NotNull @Positive Long templateId,
            @NotNull @Positive Long patientId
    ) {}

    public record StudyComplete(
            @NotNull @Size(max = 50) Map<String, JsonNode> results
    ) {}
}