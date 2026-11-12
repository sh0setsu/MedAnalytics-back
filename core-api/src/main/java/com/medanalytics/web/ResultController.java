package com.medanalytics.web;

import com.medanalytics.dto.ImportResult;
import com.medanalytics.dto.ResultDto;
import com.medanalytics.service.ImportService;
import com.medanalytics.service.LabResultService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDate;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ResultController {

    private final ImportService importService;
    private final LabResultService resultService;

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportResult importFile(@RequestParam("file") MultipartFile file) throws IOException {
        return importService.importFile(file);
    }

    @GetMapping("/results")
    public Page<ResultDto> search(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String analysisType,
            @RequestParam(required = false) String department,
            @RequestParam(required = false) String patient,
            @RequestParam(defaultValue = "false") boolean criticalOnly,
            @PageableDefault(size = 50, sort = "studyDate", direction = Sort.Direction.DESC) Pageable pageable) {
        return resultService.search(from, to, analysisType, department, patient, criticalOnly, pageable);
    }
}