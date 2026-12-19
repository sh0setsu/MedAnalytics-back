package ru.medanalytics.service;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import ru.medanalytics.domain.WardStatistic;
import ru.medanalytics.dto.Api;
import ru.medanalytics.exception.ApiException;
import ru.medanalytics.repository.WardRepository;
import ru.medanalytics.security.CurrentActor;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
public class WardService {

    private final WardRepository repository;
    private final CurrentActor actor;
    private final AuditService audit;
    private final Clock clock;

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('STATISTICIAN','ADMIN')")
    public List<Api.WardView> list(LocalDate from, LocalDate to) {
        if (to.isBefore(from)
                || ChronoUnit.DAYS.between(from, to) > 366) {
            throw ApiException.badRequest(
                    "Диапазон должен быть корректным и не длиннее 367 дат"
            );
        }

        return repository
                .findByStatisticDateBetweenOrderByStatisticDateAscDepartmentAsc(
                        from, to
                )
                .stream()
                .map(Api::ward)
                .toList();
    }

    @PreAuthorize("hasRole('STATISTICIAN')")
    public Api.WardView create(@Valid Api.WardWrite request) {
        WardStatistic statistic = new WardStatistic();
        statistic.setAuthorId(actor.id());
        apply(statistic, request);

        repository.saveAndFlush(statistic);
        audit.appendEvent("WARD_CREATED", "WARD", statistic.getId());

        return Api.ward(statistic);
    }

    @PreAuthorize("hasRole('STATISTICIAN')")
    public Api.WardView update(
            Long id, @Valid Api.WardWrite request
    ) {
        WardStatistic statistic = repository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Статистика"));

        ApiException.checkVersion(
                statistic.getVersion(), request.version()
        );

        apply(statistic, request);
        repository.saveAndFlush(statistic);
        audit.appendEvent("WARD_UPDATED", "WARD", id);

        return Api.ward(statistic);
    }

    private void apply(
            WardStatistic statistic, Api.WardWrite request
    ) {
        if (request.date().isAfter(LocalDate.now(clock))) {
            throw ApiException.badRequest(
                    "Нельзя вводить статистику за будущую дату"
            );
        }

        statistic.setStatisticDate(request.date());
        statistic.setDepartment(request.department().strip());
        statistic.setSurgeryStudies(request.surgeryStudies());
        statistic.setTherapyStudies(request.therapyStudies());
    }
}