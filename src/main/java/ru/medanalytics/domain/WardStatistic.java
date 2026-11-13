package ru.medanalytics.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Entity
@Table(name = "ward_statistic")
@Getter
@Setter
@NoArgsConstructor
public class WardStatistic {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDate statisticDate;

    @Column(nullable = false, length = 120)
    private String department;

    @Column(nullable = false)
    private int surgeryStudies;

    @Column(nullable = false)
    private int therapyStudies;

    @Column(nullable = false)
    private Long authorId;

    @Version
    private long version;
}