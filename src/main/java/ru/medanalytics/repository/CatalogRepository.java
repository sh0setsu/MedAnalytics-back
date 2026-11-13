package ru.medanalytics.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.medanalytics.domain.CatalogItem;

public interface CatalogRepository
        extends JpaRepository<CatalogItem, Long> {

    boolean existsByCode(String code);

    boolean existsByCodeAndIdNot(String code, Long id);
}