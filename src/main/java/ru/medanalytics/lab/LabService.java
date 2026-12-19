package ru.medanalytics.lab;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.medanalytics.security.CurrentActor;
import ru.medanalytics.service.AuditService;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static ru.medanalytics.exception.ApiException.*;

@Service
@RequiredArgsConstructor
@Transactional
public class LabService {
    private static final String TEMPLATE_ENTITY = "LAB_TEMPLATE";
    private static final String AUTHOR_PARAM = "author";
    private static final String ACTIVE_FIELD = "active";
    private static final String DEFINITION_FIELD = "definition";
    private static final String DEPARTMENT_PARAM = "department";

    private final LabRepository repository;
    private final CurrentActor actor;
    private final AuditService audit;
    private final Clock clock;

    @PreAuthorize("hasRole('ADMIN')")
    public JsonNode createDepartment(LabApi.DepartmentWrite request) {
        var row = repository.one("""
            INSERT INTO lab_department(name) VALUES (:name)
            RETURNING to_jsonb(lab_department)::text
            """, Map.of("name", request.name().strip())).orElseThrow();

        audit.appendEvent("DEPARTMENT_CREATED", "DEPARTMENT", id(row));
        return row;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('ADMIN')")
    public List<JsonNode> departments() {
        return repository.many("""
            SELECT to_jsonb(d)::text FROM lab_department d ORDER BY d.name, d.id
            """, Map.of());
    }

    @PreAuthorize("hasRole('ADMIN')")
    public JsonNode assignEmployee(long userId, LabApi.MembershipWrite request) {
        var user = repository.one("""
            SELECT jsonb_build_object('role', role, 'active', active)::text
            FROM app_user WHERE id = :id FOR UPDATE
            """, Map.of("id", userId)).orElseThrow(() -> notFound("Пользователь"));

        if (!user.path(ACTIVE_FIELD).asBoolean()
                || !Set.of("DOCTOR", "STATISTICIAN").contains(user.path("role").asText())) {
            throw badRequest("Назначить можно только активного врача или медсестру");
        }

        if (repository.count("""
            SELECT count(*) FROM lab_department WHERE id = :id
            """, Map.of("id", request.departmentId())) == 0) {
            throw notFound("Отделение");
        }

        var row = repository.one("""
            INSERT INTO lab_membership(user_id, department_id)
            VALUES (:userId, :departmentId)
            ON CONFLICT (user_id) DO UPDATE
            SET department_id = EXCLUDED.department_id
            RETURNING to_jsonb(lab_membership)::text
            """, Map.of("userId", userId, "departmentId", request.departmentId()))
                .orElseThrow();

        audit.appendEvent("EMPLOYEE_ASSIGNED", "USER", userId);
        return row;
    }

    @PreAuthorize("hasRole('ADMIN')")
    public JsonNode createItem(LabApi.ItemWrite request) {
        var row = repository.one("""
            INSERT INTO lab_item(kind, name) VALUES (:kind, :name)
            RETURNING to_jsonb(lab_item)::text
            """, Map.of("kind", request.kind().name(), "name", request.name().strip()))
                .orElseThrow();

        audit.appendEvent("LAB_ITEM_CREATED", "LAB_ITEM", id(row));
        return row;
    }

    @PreAuthorize("hasRole('ADMIN')")
    public JsonNode setItemActive(long itemId, boolean active) {
        var row = repository.one("""
            UPDATE lab_item SET active = :active WHERE id = :id
            RETURNING to_jsonb(lab_item)::text
            """, Map.of(ACTIVE_FIELD, active, "id", itemId))
                .orElseThrow(() -> notFound("Позиция справочника"));

        audit.appendEvent("LAB_ITEM_UPDATED", "LAB_ITEM", itemId);
        return row;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR')")
    public List<JsonNode> items(LabApi.ItemKind kind, boolean includeInactive) {
        return repository.many("""
            SELECT to_jsonb(i)::text FROM lab_item i
            WHERE i.kind = :kind AND (i.active OR :includeInactive)
            ORDER BY i.name, i.id
            """, Map.of("kind", kind.name(), "includeInactive", includeInactive));
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('DOCTOR','STATISTICIAN')")
    public List<JsonNode> templates() {
        return repository.many("""
            SELECT to_jsonb(t)::text FROM lab_template t
            WHERE t.department_id = :departmentId AND t.active
            ORDER BY t.name, t.id
            """, Map.of("departmentId", departmentId()));
    }

    @PreAuthorize("hasRole('DOCTOR')")
    public JsonNode createTemplate(LabApi.TemplateWrite request) {
        long department = departmentId();
        var definition = prepareDefinition(request);

        var row = repository.one("""
            INSERT INTO lab_template(department_id, author_id, name, definition, units)
            VALUES (:department, :author, :name, CAST(:definition AS jsonb), :units)
            RETURNING to_jsonb(lab_template)::text
            """, Map.of(
                DEPARTMENT_PARAM, department,
                AUTHOR_PARAM, actor.id(),
                "name", request.name().strip(),
                DEFINITION_FIELD, definition.json(),
                "units", definition.units()
        )).orElseThrow();

        audit.appendEvent("TEMPLATE_CREATED", TEMPLATE_ENTITY, id(row));
        return row;
    }

    @PreAuthorize("hasRole('DOCTOR')")
    public JsonNode updateTemplate(long templateId, LabApi.TemplateWrite request) {
        long department = departmentId();
        var old = lockTemplate(templateId, department);

        if (!old.path(ACTIVE_FIELD).asBoolean()) {
            throw conflict("Шаблон архивирован");
        }

        if (request.version() == null) {
            throw badRequest("Для изменения шаблона передай version");
        }

        checkVersion(old.path("version").asLong(), request.version());
        var definition = prepareDefinition(request);

        var row = repository.one("""
            UPDATE lab_template
            SET name = :name, definition = CAST(:definition AS jsonb),
                units = :units, version = version + 1
            WHERE id = :id AND department_id = :department
            RETURNING to_jsonb(lab_template)::text
            """, Map.of(
                "id", templateId,
                DEPARTMENT_PARAM, department,
                "name", request.name().strip(),
                DEFINITION_FIELD, definition.json(),
                "units", definition.units()
        )).orElseThrow();

        audit.appendEvent("TEMPLATE_UPDATED", TEMPLATE_ENTITY, templateId);
        return row;
    }

    @PreAuthorize("hasRole('DOCTOR')")
    public void archiveTemplate(long templateId, long version) {
        long department = departmentId();
        var old = lockTemplate(templateId, department);

        if (!old.path(ACTIVE_FIELD).asBoolean()) {
            return;
        }

        checkVersion(old.path("version").asLong(), version);
        repository.one("""
            UPDATE lab_template SET active = false, version = version + 1
            WHERE id = :id AND department_id = :department
            RETURNING to_jsonb(lab_template)::text
            """, Map.of("id", templateId,  DEPARTMENT_PARAM, department)).orElseThrow();

        audit.appendEvent("TEMPLATE_ARCHIVED", TEMPLATE_ENTITY, templateId);
    }

    @PreAuthorize("hasRole('STATISTICIAN')")
    public JsonNode createPatient(LabApi.PatientWrite request) {
        departmentId();

        var row = repository.one("""
            INSERT INTO lab_patient(full_name, address, phone, created_by)
            VALUES (:name, :address, :phone, :actor)
            RETURNING to_jsonb(lab_patient)::text
            """, Map.of(
                "name", request.fullName().strip(),
                "address", request.address().strip(),
                "phone", request.phone().strip(),
                "actor", actor.id()
            )).orElseThrow();

        audit.appendEvent("PATIENT_CREATED", "LAB_PATIENT", id(row));
        return row;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('STATISTICIAN')")
    public List<JsonNode> patients(String query, int page, int size) {
        departmentId();

        String q = query.strip();
        if (q.length() < 2) {
            throw badRequest("Для поиска пациента введи не менее двух символов");
        }

        return repository.many("""
            SELECT to_jsonb(p)::text FROM lab_patient p
            WHERE strpos(lower(p.full_name), lower(:q)) > 0
               OR strpos(lower(p.address), lower(:q)) > 0
            ORDER BY p.full_name, p.id
            LIMIT :size OFFSET :offset
            """, Map.of("q", q, "size", size, "offset", (long) page * size));
    }

    @PreAuthorize("hasRole('STATISTICIAN')")
    public JsonNode createStudy(LabApi.StudyCreate request) {
        long department = departmentId();
        var template = lockTemplate(request.templateId(), department);

        if (!template.path(ACTIVE_FIELD).asBoolean()) {
            throw conflict("Шаблон архивирован");
        }

        if (repository.count("""
            SELECT count(*) FROM lab_patient WHERE id = :id
            """, Map.of("id", request.patientId())) == 0) {
            throw notFound("Пациент");
        }

        // Нельзя начать новое исследование, если позиция шаблона отключена.
        validateSnapshotItems(template.path(DEFINITION_FIELD));

        var row = repository.one("""
            INSERT INTO lab_study(
                department_id, template_id, patient_id, created_by,
                template_name, definition, units
            )
            SELECT t.department_id, t.id, :patientId, :author,
                   t.name, t.definition, t.units
            FROM lab_template t
            WHERE t.id = :templateId AND t.department_id = :department
            RETURNING to_jsonb(lab_study)::text
            """, Map.of(
                "patientId", request.patientId(),
                AUTHOR_PARAM, actor.id(),
                "templateId", request.templateId(),
                DEPARTMENT_PARAM, department
        )).orElseThrow();

        audit.appendEvent("STUDY_CREATED", "LAB_STUDY", id(row));
        return row;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('STATISTICIAN')")
    public JsonNode study(long studyId) {
        return repository.one("""
            SELECT to_jsonb(s)::text FROM lab_study s
            WHERE s.id = :id AND s.department_id = :department
            """, Map.of("id", studyId, DEPARTMENT_PARAM, departmentId()))
                .orElseThrow(() -> notFound("Исследование"));
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('STATISTICIAN')")
    public List<JsonNode> studies(int page, int size) {
        return repository.many("""
            SELECT to_jsonb(s)::text FROM lab_study s
            WHERE s.department_id = :department
            ORDER BY s.id DESC LIMIT :size OFFSET :offset
            """, Map.of(DEPARTMENT_PARAM, departmentId(),
                "size", size, "offset", (long) page * size));
    }

    @PreAuthorize("hasRole('STATISTICIAN')")
    public JsonNode completeStudy(long studyId, LabApi.StudyComplete request) {
        long department = departmentId();

        var study = repository.one("""
            SELECT to_jsonb(s)::text FROM lab_study s
            WHERE s.id = :id AND s.department_id = :department
            FOR UPDATE
            """, Map.of("id", studyId, DEPARTMENT_PARAM, department))
                .orElseThrow(() -> notFound("Исследование"));

        if (!study.path("completed_at").isNull()) {
            throw conflict("Исследование уже завершено");
        }

        validateResults(study.path(DEFINITION_FIELD).path("fields"), request.results());

        var row = repository.one("""
            UPDATE lab_study
            SET results = CAST(:results AS jsonb),
                completed_at = :completedAt, completed_by = :author
            WHERE id = :id AND department_id = :department
            RETURNING to_jsonb(lab_study)::text
            """, Map.of(
                "id", studyId,
                DEPARTMENT_PARAM, department,
                "results", repository.json(request.results()),
                "completedAt", OffsetDateTime.now(clock),
                AUTHOR_PARAM, actor.id()
        )).orElseThrow();

        audit.appendEvent("STUDY_COMPLETED", "LAB_STUDY", studyId);
        return row;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('ADMIN','DOCTOR','STATISTICIAN')")
    public List<JsonNode> statistics(LocalDate from, LocalDate to,
                                     Integer year, Integer quarter) {
        Period period = period(from, to, year, quarter);

        // Для администратора — вся организация, для остальных — своё отделение.
        var user = repository.one("""
            SELECT to_jsonb(u.role)::text FROM app_user u WHERE u.id = :id
            """, Map.of("id", actor.id())).orElseThrow(() -> notFound("Пользователь"));

        long scope = "ADMIN".equals(user.asText()) ? 0L : departmentId();

        return repository.many("""
            WITH by_type AS (
                SELECT s.department_id, s.template_id,
                       count(*) AS study_count, sum(s.units) AS units
                FROM lab_study s
                WHERE s.completed_at >= :start AND s.completed_at < :end
                  AND (:scope = 0 OR s.department_id = :scope)
                GROUP BY s.department_id, s.template_id
            )
            SELECT jsonb_build_object(
                'department_id', d.id,
                'department_name', d.name,
                'study_count', sum(b.study_count),
                'units', sum(b.units),
                'by_type', jsonb_agg(
                    jsonb_build_object(
                        'template_id', t.id,
                        'template_name', t.name,
                        'study_count', b.study_count,
                        'units', b.units
                    ) ORDER BY t.name, t.id
                )
            )::text
            FROM by_type b
            JOIN lab_department d ON d.id = b.department_id
            JOIN lab_template t ON t.id = b.template_id
            GROUP BY d.id, d.name
            ORDER BY d.name, d.id
            """, Map.of(
                "scope", scope,
                "start", period.from().atStartOfDay(clock.getZone()).toOffsetDateTime(),
                "end", period.to().plusDays(1).atStartOfDay(clock.getZone()).toOffsetDateTime()
        ));
    }

    private long departmentId() {
        return repository.one("""
            SELECT to_jsonb(m.department_id)::text
            FROM lab_membership m WHERE m.user_id = :userId
            """, Map.of("userId", actor.id()))
                .orElseThrow(() -> forbidden()).asLong();
    }

    private JsonNode lockTemplate(long templateId, long department) {
        return repository.one("""
            SELECT to_jsonb(t)::text FROM lab_template t
            WHERE t.id = :id AND t.department_id = :department
            FOR UPDATE
            """, Map.of("id", templateId, DEPARTMENT_PARAM, department))
                .orElseThrow(() -> notFound("Шаблон"));
    }

    private Definition prepareDefinition(LabApi.TemplateWrite request) {
        List<String> keys = request.fields().stream().map(LabApi.ResultField::key).toList();
        if (new HashSet<>(keys).size() != keys.size()) {
            throw badRequest("Ключи полей результатов не должны повторяться");
        }

        var equipmentIds = request.equipment().stream()
                .map(LabApi.EquipmentUse::equipmentId).toList();

        checkItems(request.supplyIds(), LabApi.ItemKind.SUPPLY);
        checkItems(equipmentIds, LabApi.ItemKind.EQUIPMENT);

        BigDecimal units = request.equipment().stream()
                .map(LabApi.EquipmentUse::units)
                .reduce(new BigDecimal("0.00"), BigDecimal::add);

        return new Definition(repository.json(Map.of(
                "fields", request.fields(),
                "supplyIds", request.supplyIds(),
                "equipment", request.equipment()
        )), units);
    }

    private void validateSnapshotItems(JsonNode definition) {
        var supplies = new java.util.ArrayList<Long>();
        var equipment = new java.util.ArrayList<Long>();
        definition.path("supplyIds").forEach(item -> supplies.add(item.asLong()));
        definition.path("equipment").forEach(item ->
                equipment.add(item.path("equipmentId").asLong()));

        checkItems(supplies, LabApi.ItemKind.SUPPLY);
        checkItems(equipment, LabApi.ItemKind.EQUIPMENT);
    }

    private void checkItems(List<Long> ids, LabApi.ItemKind kind) {
        if (ids.isEmpty()) {
            return;
        }

        if (new HashSet<>(ids).size() != ids.size()) {
            throw badRequest("Позиции справочника не должны повторяться");
        }

        long found = repository.count("""
            SELECT count(*) FROM lab_item
            WHERE id IN (:ids) AND kind = :kind AND active
            """, Map.of("ids", ids, "kind", kind.name()));

        if (found != ids.size()) {
            throw badRequest("Одна из позиций не найдена, отключена или имеет неверный тип: "
                    + kind.name());
        }
    }

    private void validateResults(JsonNode fields, Map<String, JsonNode> results) {
        if (results.size() != fields.size()) {
            throw badRequest("Передай все поля шаблона и не добавляй лишние");
        }

        for (JsonNode field : fields) {
            String key = field.path("key").asText();
            JsonNode value = results.get(key);
            boolean valid = value != null && switch (field.path("type").asText()) {
                case "NUMBER" -> value.isNumber() && !Double.isNaN(value.doubleValue());
                case "TEXT" -> value.isTextual() && !value.asText().isBlank()
                        && value.asText().length() <= 1000;
                default -> false;
            };

            if (!valid) {
                throw badRequest("Некорректное или отсутствующее поле результата: " + key);
            }
        }
    }

    private Period period(LocalDate from, LocalDate to, Integer year, Integer quarter) {
        if (from != null || to != null) {
            if (from == null || to == null || year != null || quarter != null
                    || to.isBefore(from) || from.getYear() < 2000 || to.getYear() > 2100) {
                throw badRequest("Укажи корректный from/to без year/quarter");
            }
            return new Period(from, to);
        }

        if (year == null || year < 2000 || year > 2100
                || quarter != null && (quarter < 1 || quarter > 4)) {
            throw badRequest("Укажи year (2000–2100) и, при необходимости, quarter (1–4)");
        }

        LocalDate start = LocalDate.of(year, quarter == null ? 1 : (quarter - 1) * 3 + 1, 1);
        return new Period(start, start.plusMonths(quarter == null ? 12 : 3).minusDays(1));
    }

    private long id(JsonNode row) {
        return row.path("id").asLong();
    }

    private record Definition(String json, BigDecimal units) {}
    private record Period(LocalDate from, LocalDate to) {}
}