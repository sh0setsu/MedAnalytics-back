package ru.medanalytics.search;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.medanalytics.lab.LabRepository;
import ru.medanalytics.security.CurrentActor;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SearchService {
    private static final Set<String> TYPES =
            Set.of("TEMPLATE", "STUDY", "PATIENT", "ITEM", "DEPARTMENT", "USER");

    private final LabRepository repository;
    private final CurrentActor actor;
    private final Clock clock;

    // text_plain идёт в ответ; searchable используется только для совпадений.
    private static final String DOCUMENTS = """
        WITH viewer AS (
            SELECT u.role, m.department_id
            FROM app_user u LEFT JOIN lab_membership m ON m.user_id = u.id
            WHERE u.id = :viewer AND u.active AND u.email_verified
        ), docs(type, id, title, text_plain, searchable, author_id, created_at) AS (
            SELECT 'TEMPLATE', t.id, t.name, 'Шаблон исследования',
                   concat_ws(' ', t.name,
                       jsonb_path_query_array(t.definition, '$.fields[*].label')::text),
                   t.author_id, t.created_at
            FROM lab_template t CROSS JOIN viewer v
            WHERE t.active AND (v.role = 'ADMIN' OR t.department_id = v.department_id)

            UNION ALL
            SELECT 'STUDY', s.id, s.template_name, d.name,
                   concat_ws(' ', s.template_name, d.name, p.full_name,
                       jsonb_path_query_array(s.results, '$.*')::text),
                   s.created_by, s.created_at
            FROM lab_study s
            JOIN lab_department d ON d.id = s.department_id
            JOIN lab_patient p ON p.id = s.patient_id
            CROSS JOIN viewer v
            WHERE v.role = 'ADMIN' OR s.department_id = v.department_id

            UNION ALL
            SELECT 'PATIENT', p.id, p.full_name, p.address,
                   concat_ws(' ', p.full_name, p.address, p.phone),
                   p.created_by, p.created_at
            FROM lab_patient p CROSS JOIN viewer v
            WHERE v.role = 'ADMIN'
               OR (v.role = 'STATISTICIAN' AND v.department_id IS NOT NULL)
               OR (v.role = 'DOCTOR' AND EXISTS (
                   SELECT 1 FROM lab_study s
                   WHERE s.patient_id = p.id AND s.department_id = v.department_id
               ))

            UNION ALL
            SELECT 'ITEM', i.id, i.name, i.kind, concat_ws(' ', i.name, i.kind),
                   NULL::bigint, i.created_at
            FROM lab_item i CROSS JOIN viewer v WHERE v.role = 'ADMIN'

            UNION ALL
            SELECT 'DEPARTMENT', d.id, d.name, 'Отделение', d.name,
                   NULL::bigint, d.created_at
            FROM lab_department d CROSS JOIN viewer v WHERE v.role = 'ADMIN'

            UNION ALL
            SELECT 'USER', u.id, u.full_name, u.email,
                   concat_ws(' ', u.full_name, u.email, u.role),
                   NULL::bigint, u.created_at
            FROM app_user u CROSS JOIN viewer v WHERE v.role = 'ADMIN'
        )
        """;

    public JsonNode search(Filters filtersRequest) {
        String rawQuery = filtersRequest.q();
        String rawTypes = filtersRequest.type();
        String rawAuthor = filtersRequest.author();
        String rawFrom = filtersRequest.from();
        String rawTo = filtersRequest.to();
        String sort = filtersRequest.sort();
        String rawPage = filtersRequest.page();
        String rawSize = filtersRequest.size();

        String q = rawQuery == null ? "" : rawQuery.strip();
        if (q.length() < 2 || q.length() > 200) {
            throw new InvalidFilter("q", "Запрос должен содержать от 2 до 200 символов");
        }

        int page = integer("page", rawPage, 0, Integer.MAX_VALUE);
        int size = integer("size", rawSize, 1, 100);
        LocalDate from = date("from", rawFrom);
        LocalDate to = date("to", rawTo);
        if (from != null && to != null && to.isBefore(from)) {
            throw new InvalidFilter("to", "Дата окончания не может быть раньше начала");
        }

        String order = switch (sort) {
            case "relevance" -> "score DESC, created_at DESC NULLS LAST, type, id";
            case "date_desc" -> "created_at DESC NULLS LAST, type, id";
            case "date_asc" -> "created_at ASC NULLS LAST, type, id";
            case "title" -> "lower(title), type, id";
            default -> throw new InvalidFilter("sort", "Неизвестный порядок сортировки");
        };

        Map<String, Object> params = new HashMap<>();
        params.put("viewer", actor.id());
        params.put("q", q);
        params.put("page", page);
        params.put("size", size);
        params.put("offset", (long) page * size);

        var filters = new StringBuilder();
        if (rawAuthor != null && !rawAuthor.isBlank()) {
            params.put("author", authorId(rawAuthor));
            filters.append(" AND d.author_id = :author");
        }
        if (from != null) {
            params.put("start", from.atStartOfDay(clock.getZone()).toOffsetDateTime());
            filters.append(" AND d.created_at >= :start");
        }
        if (to != null) {
            params.put("end", to.plusDays(1).atStartOfDay(clock.getZone()).toOffsetDateTime());
            filters.append(" AND d.created_at < :end");
        }

        String typeFilter = "";
        if (rawTypes != null && !rawTypes.isBlank()) {
            var types = Arrays.stream(rawTypes.split(",", -1)).map(String::strip).toList();
            if (!TYPES.containsAll(types)) {
                throw new InvalidFilter("type", "Неизвестная категория поиска");
            }
            params.put("types", new HashSet<>(types));
            typeFilter = " WHERE type IN (:types)";
        }

        String sql = DOCUMENTS + """
            , query AS (
                SELECT plainto_tsquery('simple', :q) AS terms
            ), matched AS (
                SELECT d.*, ts_rank(x.vector, q.terms) AS score
                FROM docs d CROSS JOIN query q
                CROSS JOIN LATERAL (
                    SELECT to_tsvector('simple', d.searchable) AS vector
                ) x
                WHERE x.vector @@ q.terms
            """ + filters + """
            ), selected AS (
                SELECT * FROM matched
            """ + typeFilter + """
            ), ordered AS (
                SELECT *, row_number() OVER (ORDER BY %s) AS position
                FROM selected
            ), page_rows AS (
                SELECT * FROM ordered ORDER BY position LIMIT :size OFFSET :offset
            ), totals AS (
                SELECT count(*) AS total FROM selected
            )
            SELECT jsonb_build_object(
                'items', COALESCE((
                    SELECT jsonb_agg(jsonb_build_object(
                        'type', r.type,
                        'id', r.id,
                        'title', r.title,
                        'text', r.text_plain,
                        'author', CASE WHEN u.id IS NOT NULL
                            THEN jsonb_build_object('id', u.id, 'fullName', u.full_name)
                            ELSE NULL END,
                        'createdAt', r.created_at
                    ) ORDER BY r.position)
                    FROM page_rows r LEFT JOIN app_user u ON u.id = r.author_id
                ), '[]'::jsonb),
                'page', CAST(:page AS integer),
                'size', CAST(:size AS integer),
                'totalElements', totals.total,
                'totalPages', ceil(totals.total::numeric / :size),
                'facets', COALESCE((
                    SELECT jsonb_object_agg(f.type, f.total)
                    FROM (SELECT type, count(*) AS total FROM matched GROUP BY type) f
                ), '{}'::jsonb)
            )::text
            FROM totals
            """.formatted(order);

        return repository.one(sql, params).orElseThrow();
    }

    public JsonNode authors() {
        return repository.one(DOCUMENTS + """
            SELECT COALESCE(jsonb_agg(
                jsonb_build_object('id', u.id, 'fullName', u.full_name)
                ORDER BY u.full_name, u.id
            ), '[]'::jsonb)::text
            FROM app_user u
            WHERE EXISTS (SELECT 1 FROM docs d WHERE d.author_id = u.id)
            """, Map.of("viewer", actor.id())).orElseThrow();
    }

    private static int integer(String field, String raw, int min, int max) {
        try {
            int value = Integer.parseInt(raw);
            if (value < min || value > max) {
                throw new NumberFormatException();
            }
            return value;
        } catch (NumberFormatException ex) {
            throw new InvalidFilter(field, "Допустимое значение: " + min + "–" + max);
        }
    }

    private static long authorId(String raw) {
        try {
            long id = Long.parseLong(raw);
            if (id < 1) {
                throw new NumberFormatException();
            }
            return id;
        } catch (NumberFormatException ex) {
            throw new InvalidFilter("author", "Укажи положительный ID автора");
        }
    }

    private static LocalDate date(String field, String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            if (!raw.matches("\\d{4}-\\d{2}-\\d{2}")) {
                throw new InvalidFilter(field, "Используй формат YYYY-MM-DD");
            }
            return LocalDate.parse(raw);
        } catch (DateTimeParseException ex) {
            throw new InvalidFilter(field, "Некорректная дата");
        }
    }

    public static final class InvalidFilter extends RuntimeException {
        private final String field;

        public InvalidFilter(String field, String message) {
            super(message);
            this.field = field;
        }

        public String field() {
            return field;
        }
    }

    public record Filters(
            String q, String type, String author, String from, String to,
            String sort, String page, String size
    ) {}
}