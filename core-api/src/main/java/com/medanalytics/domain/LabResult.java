package com.medanalytics.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "lab_result")
@Getter @Setter @NoArgsConstructor
public class LabResult {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "patient_id")
    private Patient patient;

    @Column(name = "study_date", nullable = false)
    private LocalDate studyDate;

    @Column(name = "analysis_type", nullable = false)
    private String analysisType;

    @Column(name = "result_value", nullable = false, precision = 14, scale = 4)
    private BigDecimal value;

    private String unit;
    private String department;

    @Column(nullable = false)
    private boolean critical;
}