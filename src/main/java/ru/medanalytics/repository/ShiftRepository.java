package ru.medanalytics.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import ru.medanalytics.domain.WorkShift;

import java.time.LocalDate;
import java.util.Optional;

public interface ShiftRepository extends JpaRepository<WorkShift, Long> {

    Page<WorkShift> findByDoctorIdOrderByWorkDateDesc(
            Long doctorId, Pageable pageable
    );

    Optional<WorkShift> findByDoctorIdAndWorkDate(
            Long doctorId, LocalDate date
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from WorkShift s where s.id = :id")
    Optional<WorkShift> lockById(@Param("id") Long id);
}