package ru.medanalytics.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.medanalytics.domain.WorkEntry;

import java.util.List;

public interface EntryRepository extends JpaRepository<WorkEntry, Long> {

    List<WorkEntry> findByShiftIdOrderById(Long shiftId);
}