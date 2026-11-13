package ru.medanalytics.service;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.medanalytics.dto.Api;
import ru.medanalytics.exception.ApiException;
import ru.medanalytics.repository.*;
import ru.medanalytics.security.CurrentActor;

import java.math.*;
import java.time.*;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReportService {

    private final ShiftRepository shifts;
    private final EntryRepository entries;
    private final WardRepository wards;
    private final CurrentActor actor;

    @PreAuthorize("hasRole('DOCTOR')")
    public Api.DailyReport daily(LocalDate date) {
        Long doctorId = actor.id();

        List<Api.EntryView> lines = shifts
                .findByDoctorIdAndWorkDate(doctorId, date)
                .map(s -> entries.findByShiftIdOrderById(s.getId())
                        .stream()
                        .map(Api::entry)
                        .toList())
                .orElseGet(List::of);

        long quantity = lines.stream()
                .mapToLong(Api.EntryView::quantity)
                .sum();

        BigDecimal total = lines.stream()
                .map(Api.EntryView::totalUnits)
                .reduce(new BigDecimal("0.00"), BigDecimal::add);

        return new Api.DailyReport(
                doctorId, date, lines, quantity, total
        );
    }

    @PreAuthorize("hasAnyRole('STATISTICIAN','ADMIN')")
    public Api.WardReport ward(int year, Integer quarter) {
        if (year < 2000 || year > 2100
                || quarter != null && (quarter < 1 || quarter > 4)) {
            throw ApiException.badRequest(
                    "Год: 2000–2100; квартал: 1–4"
            );
        }

        int month = quarter == null ? 1 : (quarter - 1) * 3 + 1;
        LocalDate from = LocalDate.of(year, month, 1);
        LocalDate to = quarter == null
                ? from.plusYears(1).minusDays(1)
                : from.plusMonths(3).minusDays(1);

        WardRepository.Totals totals = wards.aggregate(from, to);

        long surgery = totals.getSurgery();
        long therapy = totals.getTherapy();
        long total = surgery + therapy;

        return new Api.WardReport(
                from, to, surgery, therapy, total,
                percent(surgery, total),
                percent(therapy, total)
        );
    }

    private BigDecimal percent(long part, long total) {
        if (total == 0) {
            return new BigDecimal("0.00");
        }

        return BigDecimal.valueOf(part)
                .multiply(BigDecimal.valueOf(100))
                .divide(
                        BigDecimal.valueOf(total),
                        2,
                        RoundingMode.HALF_UP
                );
    }
}