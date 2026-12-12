package ru.medanalytics.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.extern.log4j.Log4j2;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import ru.medanalytics.security.CurrentActor;

@RestController
@RequestMapping("/api/v1/client-logs")
@Log4j2
public class ClientLogController {

    private final CurrentActor actor;

    public ClientLogController(CurrentActor actor) {
        this.actor = actor;
    }

    public enum Event {
        STUDY_COMPLETED, STUDY_COMPLETE_FAILED
    }

    public record ClientLogRequest(
            @NotNull Event event,
            @Min(400) @Max(599) Integer status
    ) {}

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void receive(@Valid @RequestBody ClientLogRequest request) {
        Long userId = actor.id();

        switch (request.event()) {
            case STUDY_COMPLETED ->
                    log.info("CLIENT_EVENT userId={} event=STUDY_COMPLETED", userId);
            case STUDY_COMPLETE_FAILED ->
                    log.warn("CLIENT_EVENT userId={} event=STUDY_COMPLETE_FAILED httpStatus={}",
                            userId, request.status());
        }
    }
}