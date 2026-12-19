package ru.medanalytics.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import ru.medanalytics.domain.AuditEvent;
import ru.medanalytics.dto.Api;
import ru.medanalytics.repository.AuditRepository;
import ru.medanalytics.security.CurrentActor;

import java.time.Clock;

@Service
@RequiredArgsConstructor
public class AuditService {

    private final AuditRepository repository;
    private final CurrentActor actor;
    private final Clock clock;

    @Transactional
    public void appendEvent(String action, String type, Long id) {
        saveEvent(actor.optionalId(), action, type, id);
    }

    @Transactional
    public void recordAs(Long actorId, String action, String type, Long id) {
        saveEvent(actorId, action, type, id);
    }

    private void saveEvent(Long actorId, String action, String type, Long id) {
        AuditEvent event = new AuditEvent();
        event.setOccurredAt(clock.instant());
        event.setActorId(actorId);
        event.setAction(action);
        event.setEntityType(type);
        event.setEntityId(id);
        repository.save(event);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('ADMIN')")
    public Api.PageView<Api.AuditView> list(Pageable pageable) {
        Pageable sorted = PageRequest.of(
                pageable.getPageNumber(),
                pageable.getPageSize(),
                Sort.by(Sort.Direction.DESC, "id")
        );

        return Api.page(repository.findAll(sorted).map(Api::audit));
    }
}