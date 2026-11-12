package com.medanalytics.repository;

import com.medanalytics.domain.ReferenceRange;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReferenceRangeRepository extends JpaRepository<ReferenceRange, Long> { }