package ru.medanalytics.service;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import ru.medanalytics.domain.CatalogItem;
import ru.medanalytics.dto.Api;
import ru.medanalytics.exception.ApiException;
import ru.medanalytics.repository.CatalogRepository;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class CatalogService {

    private final CatalogRepository repository;
    private final AuditService audit;

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public Api.PageView<Api.CatalogView> list(Pageable pageable) {
        return Api.page(repository.findAll(pageable).map(Api::catalog));
    }

    @PreAuthorize("hasRole('ADMIN')")
    public Api.CatalogView create(@Valid Api.CatalogWrite request) {
        if (repository.existsByCode(request.code())) {
            throw ApiException.conflict("Код услуги уже существует");
        }

        CatalogItem item = new CatalogItem();
        apply(item, request);

        repository.saveAndFlush(item);
        audit.appendEvent("CATALOG_CREATED", "CATALOG", item.getId());

        return Api.catalog(item);
    }

    @PreAuthorize("hasRole('ADMIN')")
    public Api.CatalogView update(
            Long id, @Valid Api.CatalogWrite request
    ) {
        CatalogItem item = repository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Услуга"));

        ApiException.checkVersion(item.getVersion(), request.version());

        if (repository.existsByCodeAndIdNot(request.code(), id)) {
            throw ApiException.conflict("Код услуги уже существует");
        }

        apply(item, request);
        repository.saveAndFlush(item);
        audit.appendEvent("CATALOG_UPDATED", "CATALOG", id);

        return Api.catalog(item);
    }

    private void apply(CatalogItem item, Api.CatalogWrite request) {
        item.setCode(request.code());
        item.setName(request.name().strip());
        item.setUnits(request.units());
        item.setActive(request.active());
    }
}