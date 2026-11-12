package com.medanalytics.repository;

import com.medanalytics.domain.LabResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface LabResultRepository
        extends JpaRepository<LabResult, Long>, JpaSpecificationExecutor<LabResult> { }