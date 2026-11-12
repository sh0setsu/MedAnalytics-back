package ru.medanalytics.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import ru.medanalytics.dto.Api;
import ru.medanalytics.service.ReportExporter;
import ru.medanalytics.service.ReportService;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reports;
    private final ReportExporter exporter;

    @GetMapping("/daily")
    public Api.DailyReport daily(
            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate date
    ) {
        return reports.daily(date);
    }

    @GetMapping("/daily/export")
    public ResponseEntity<byte[]> dailyExport(
            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate date,
            @RequestParam ReportExporter.Format format
    ) {
        return file(
                exporter.daily(reports.daily(date), format),
                "daily-" + date,
                format
        );
    }

    @GetMapping("/ward")
    public Api.WardReport ward(
            @RequestParam int year,
            @RequestParam(required = false) Integer quarter
    ) {
        return reports.ward(year, quarter);
    }

    @GetMapping("/ward/export")
    public ResponseEntity<byte[]> wardExport(
            @RequestParam int year,
            @RequestParam(required = false) Integer quarter,
            @RequestParam ReportExporter.Format format
    ) {
        return file(
                exporter.ward(reports.ward(year, quarter), format),
                "ward-" + year + (quarter == null ? "" : "-q" + quarter),
                format
        );
    }

    private ResponseEntity<byte[]> file(
            byte[] bytes,
            String name,
            ReportExporter.Format format
    ) {
        boolean pdf = format == ReportExporter.Format.PDF;
        String extension = pdf ? "pdf" : "xlsx";
        String contentType = pdf
                ? "application/pdf"
                : "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(name + "." + extension)
                                .build().toString()
                )
                .body(bytes);
    }
}