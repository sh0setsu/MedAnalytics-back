package com.medanalytics.service;

import com.medanalytics.domain.LabResult;
import com.medanalytics.dto.ResultDto;
import com.medanalytics.repository.LabResultRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class LabResultService {

    private final LabResultRepository repository;

    @Transactional(readOnly = true)
    public Page<ResultDto> search(LocalDate from, LocalDate to, String analysisType,
                                  String department, String patient, boolean criticalOnly,
                                  Pageable pageable) {
        Specification<LabResult> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (from != null) p.add(cb.greaterThanOrEqualTo(root.get("studyDate"), from));
            if (to != null) p.add(cb.lessThanOrEqualTo(root.get("studyDate"), to));
            if (hasText(analysisType))
                p.add(cb.equal(cb.lower(root.get("analysisType")), analysisType.toLowerCase()));
            if (hasText(department))
                p.add(cb.equal(cb.lower(root.get("department")), department.toLowerCase()));
            if (hasText(patient))
                p.add(cb.like(cb.lower(root.join("patient").get("fullName")),
                        "%" + patient.toLowerCase() + "%"));
            if (criticalOnly) p.add(cb.isTrue(root.get("critical")));
            return cb.and(p.toArray(new Predicate[0]));
        };
        return repository.findAll(spec, pageable).map(ResultDto::from);
    }

    private static boolean hasText(String s) {
        return s != null && !s.isBlank();
    }
}