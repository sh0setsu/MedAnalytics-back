package com.medanalytics.dto;

import com.medanalytics.domain.LabResult;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ResultDto(Long id, String patient, LocalDate studyDate, String analysisType,
                        BigDecimal value, String unit, String department, boolean critical) {
    public static ResultDto from(LabResult r) {
        return new ResultDto(r.getId(), r.getPatient().getFullName(), r.getStudyDate(),
                r.getAnalysisType(), r.getValue(), r.getUnit(), r.getDepartment(), r.isCritical());
    }
}