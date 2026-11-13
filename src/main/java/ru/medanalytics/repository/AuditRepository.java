package ru.medanalytics.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.medanalytics.domain.AuditEvent;

public interface AuditRepository extends JpaRepository<AuditEvent, Long> {
}