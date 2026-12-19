package ru.medanalytics.service;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import ru.medanalytics.domain.*;
import ru.medanalytics.dto.Api;
import ru.medanalytics.exception.ApiException;
import ru.medanalytics.repository.*;
import ru.medanalytics.security.CurrentActor;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

@Service
@Validated
@RequiredArgsConstructor
@Transactional
@PreAuthorize("hasRole('DOCTOR')")
public class WorkloadService {
    private static final String ENTRY_ENTITY = "ENTRY";

    private final ShiftRepository shifts;
    private final EntryRepository entries;
    private final CatalogRepository catalog;
    private final CurrentActor actor;
    private final AuditService audit;
    private final Clock clock;

    public Api.ShiftView open() {
        Long doctorId = actor.id();
        LocalDate today = LocalDate.now(clock);

        if (shifts.findByDoctorIdAndWorkDate(doctorId, today).isPresent()) {
            throw ApiException.conflict("Смена на сегодня уже существует");
        }

        WorkShift shift = new WorkShift();
        shift.setDoctorId(doctorId);
        shift.setWorkDate(today);
        shift.setOpenedAt(clock.instant());

        shifts.saveAndFlush(shift);
        audit.appendEvent("SHIFT_OPENED", "SHIFT", shift.getId());

        return Api.shift(shift);
    }

    @Transactional(readOnly = true)
    public Api.PageView<Api.ShiftView> list(Pageable pageable) {
        return Api.page(
                shifts.findByDoctorIdOrderByWorkDateDesc(
                        actor.id(), pageable
                ).map(Api::shift)
        );
    }

    public Api.ShiftView close(Long id) {
        WorkShift shift = ownedShift(id, true);

        if (shift.getClosedAt() == null) {
            shift.setClosedAt(clock.instant());
            shifts.saveAndFlush(shift);
            audit.appendEvent("SHIFT_CLOSED", "SHIFT", id);
        }

        return Api.shift(shift);
    }

    @Transactional(readOnly = true)
    public List<Api.EntryView> entries(Long shiftId) {
        ownedShift(shiftId, false);

        return entries.findByShiftIdOrderById(shiftId).stream()
                .map(Api::entry)
                .toList();
    }

    public Api.EntryView add(
            Long shiftId, @Valid Api.EntryCreate request
    ) {
        editableShift(shiftId);

        CatalogItem item = catalog.findById(request.catalogItemId())
                .filter(CatalogItem::isActive)
                .orElseThrow(() ->
                        ApiException.notFound("Активная услуга")
                );

        WorkEntry entry = new WorkEntry();
        entry.setShiftId(shiftId);
        entry.setCatalogItemId(item.getId());
        entry.setServiceCode(item.getCode());
        entry.setServiceName(item.getName());
        entry.setUnitValue(item.getUnits());
        entry.setQuantity(request.quantity());

        entries.saveAndFlush(entry);
        audit.appendEvent("ENTRY_CREATED", ENTRY_ENTITY, entry.getId());

        return Api.entry(entry);
    }

    public Api.EntryView update(
            Long id, @Valid Api.EntryUpdate request
    ) {
        WorkEntry entry = requireEntry(id);

        editableShift(entry.getShiftId());
        ApiException.checkVersion(entry.getVersion(), request.version());

        entry.setQuantity(request.quantity());

        entries.saveAndFlush(entry);
        audit.appendEvent("ENTRY_UPDATED", ENTRY_ENTITY, id);

        return Api.entry(entry);
    }

    public void delete(Long id, Long version) {
        WorkEntry entry = requireEntry(id);

        editableShift(entry.getShiftId());
        ApiException.checkVersion(entry.getVersion(), version);

        entries.delete(entry);
        entries.flush();
        audit.appendEvent("ENTRY_DELETED", ENTRY_ENTITY, id);
    }

    private WorkEntry requireEntry(Long id) {
        return entries.findById(id)
                .orElseThrow(() -> ApiException.notFound("Запись"));
    }

    private WorkShift editableShift(Long id) {
        WorkShift shift = ownedShift(id, true);

        if (shift.getClosedAt() != null
                || !shift.getWorkDate().equals(LocalDate.now(clock))) {
            throw ApiException.conflict(
                    "Изменение возможно только в текущей открытой смене"
            );
        }

        return shift;
    }

    private WorkShift ownedShift(Long id, boolean lock) {
        WorkShift shift = (lock
                ? shifts.lockById(id)
                : shifts.findById(id))
                .orElseThrow(() -> ApiException.notFound("Смена"));

        if (!shift.getDoctorId().equals(actor.id())) {
            throw ApiException.forbidden();
        }

        return shift;
    }
}