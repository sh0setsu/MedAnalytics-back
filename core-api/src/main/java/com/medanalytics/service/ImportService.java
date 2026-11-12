package com.medanalytics.service;

import com.medanalytics.domain.LabResult;
import com.medanalytics.domain.Patient;
import com.medanalytics.domain.ReferenceRange;
import com.medanalytics.dto.ImportResult;
import com.medanalytics.repository.LabResultRepository;
import com.medanalytics.repository.PatientRepository;
import com.medanalytics.repository.ReferenceRangeRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.poi.ss.usermodel.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Ожидаемые колонки (первая строка - заголовок):
 * 0 ФИО | 1 Дата исследования | 2 Тип анализа | 3 Значение | 4 Единица (опц.) | 5 Отделение (опц.)
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ImportService {

    private static final int COLS = 6;
    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            DateTimeFormatter.ofPattern("dd.MM.yyyy"), DateTimeFormatter.ISO_LOCAL_DATE);

    private final PatientRepository patients;
    private final LabResultRepository results;
    private final ReferenceRangeRepository ranges;

    @Transactional
    public ImportResult importFile(MultipartFile file) throws IOException {
        String name = Optional.ofNullable(file.getOriginalFilename()).orElse("").toLowerCase();
        List<String[]> rows;
        if (name.endsWith(".csv")) {
            rows = readCsv(file.getInputStream());
        } else if (name.endsWith(".xlsx")) {
            rows = readXlsx(file.getInputStream());
        } else {
            throw new IllegalArgumentException("Поддерживаются только файлы .xlsx и .csv");
        }
        return process(rows);
    }

    private ImportResult process(List<String[]> rows) {
        Map<String, ReferenceRange> rangeByType = ranges.findAll().stream()
                .collect(Collectors.toMap(r -> r.getAnalysisType().toLowerCase(), Function.identity()));

        List<String> errors = new ArrayList<>();
        int imported = 0;

        for (int i = 1; i < rows.size(); i++) {          // строка 0 - заголовок
            String[] c = rows.get(i);
            int line = i + 1;
            if (Arrays.stream(c).allMatch(s -> s == null || s.isBlank())) continue;
            try {
                String fullName = required(c[0], "ФИО");
                LocalDate date = parseDate(required(c[1], "Дата исследования"));
                String type = required(c[2], "Тип анализа");
                BigDecimal value = new BigDecimal(required(c[3], "Значение").replace(',', '.'));

                Patient patient = patients.findFirstByFullNameIgnoreCase(fullName).orElseGet(() -> {
                    Patient p = new Patient();
                    p.setFullName(fullName);
                    return patients.save(p);
                });

                LabResult r = new LabResult();
                r.setPatient(patient);
                r.setStudyDate(date);
                r.setAnalysisType(type);
                r.setValue(value);
                r.setUnit(blankToNull(c[4]));
                r.setDepartment(blankToNull(c[5]));
                ReferenceRange range = rangeByType.get(type.toLowerCase());
                r.setCritical(range != null && range.isOutOfRange(value));
                results.save(r);
                imported++;
            } catch (IllegalArgumentException e) {   // включает NumberFormatException
                errors.add("Строка " + line + ": " + e.getMessage());
            }
        }
        log.info("Импорт завершён: загружено {}, ошибок {}", imported, errors.size());
        return new ImportResult(imported, errors.size(), errors);
    }

    // ---------- чтение файлов ----------

    private List<String[]> readCsv(InputStream in) throws IOException {
        String text = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\uFEFF", "");
        char delimiter = text.lines().findFirst().orElse("").contains(";") ? ';' : ',';
        CSVFormat format = CSVFormat.DEFAULT.builder().setDelimiter(delimiter).setTrim(true).build();
        List<String[]> rows = new ArrayList<>();
        try (CSVParser parser = CSVParser.parse(text, format)) {
            for (CSVRecord rec : parser) {
                String[] cells = new String[COLS];
                for (int i = 0; i < COLS; i++) cells[i] = i < rec.size() ? rec.get(i) : "";
                rows.add(cells);
            }
        }
        return rows;
    }

    private List<String[]> readXlsx(InputStream in) throws IOException {
        List<String[]> rows = new ArrayList<>();
        DataFormatter fmt = new DataFormatter();
        try (Workbook wb = WorkbookFactory.create(in)) {
            Sheet sheet = wb.getSheetAt(0);
            for (Row row : sheet) {
                String[] cells = new String[COLS];
                for (int i = 0; i < COLS; i++) {
                    Cell cell = row.getCell(i);
                    if (cell == null) { cells[i] = ""; continue; }
                    if (i == 1 && cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
                        cells[i] = cell.getLocalDateTimeCellValue().toLocalDate().toString();
                    } else {
                        cells[i] = fmt.formatCellValue(cell).trim();
                    }
                }
                rows.add(cells);
            }
        }
        return rows;
    }

    // ---------- утилиты ----------

    private static String required(String s, String field) {
        if (s == null || s.isBlank()) throw new IllegalArgumentException("не заполнено поле «" + field + "»");
        return s.trim();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static LocalDate parseDate(String s) {
        for (DateTimeFormatter f : DATE_FORMATS) {
            try { return LocalDate.parse(s, f); } catch (DateTimeParseException ignored) { }
        }
        throw new IllegalArgumentException("неверный формат даты «" + s + "» (ожидается ДД.ММ.ГГГГ)");
    }
}