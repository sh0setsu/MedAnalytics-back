package ru.medanalytics.repository;

import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import ru.medanalytics.domain.WardStatistic;

import java.time.LocalDate;
import java.util.List;

public interface WardRepository extends JpaRepository<WardStatistic, Long> {

    List<WardStatistic>
    findByStatisticDateBetweenOrderByStatisticDateAscDepartmentAsc(
            LocalDate from, LocalDate to
    );

    @Query("""
        select coalesce(sum(w.surgeryStudies), 0) as surgery,
               coalesce(sum(w.therapyStudies), 0) as therapy
        from WardStatistic w
        where w.statisticDate between :from and :to
        """)
    Totals aggregate(
            @Param("from") LocalDate from,
            @Param("to") LocalDate to
    );

    interface Totals {
        Long getSurgery();
        Long getTherapy();
    }
}