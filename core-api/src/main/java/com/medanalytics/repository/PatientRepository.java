package com.medanalytics.repository;

import com.medanalytics.domain.Patient;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PatientRepository extends JpaRepository<Patient, Long> {
    Optional<Patient> findFirstByFullNameIgnoreCase(String fullName);
}