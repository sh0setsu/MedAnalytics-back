package com.medanalytics.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Table(name = "reference_range")
@Getter @Setter @NoArgsConstructor
public class ReferenceRange {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "analysis_type", nullable = false, unique = true)
    private String analysisType;

    @Column(name = "min_value")
    private BigDecimal minValue;

    @Column(name = "max_value")
    private BigDecimal maxValue;

    private String unit;

    public boolean isOutOfRange(BigDecimal v) {
        return (minValue != null && v.compareTo(minValue) < 0)
                || (maxValue != null && v.compareTo(maxValue) > 0);
    }
}