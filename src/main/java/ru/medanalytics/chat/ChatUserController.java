package ru.medanalytics.chat;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import ru.medanalytics.repository.UserRepository;
import ru.medanalytics.security.CurrentActor;

import java.util.List;

@RestController
@RequestMapping("/api/v1/chat/users")
@RequiredArgsConstructor
@Validated
public class ChatUserController {

    private final UserRepository users;
    private final CurrentActor actor;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public UserPage list(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        var slice = users.findByActiveTrueAndIdNot(
                actor.id(),
                PageRequest.of(page, size, Sort.by("fullName", "id"))
        );

        return new UserPage(
                slice.getContent().stream()
                        .map(u -> new ChatUser(u.getId(), u.getFullName()))
                        .toList(),
                page, size, slice.hasNext()
        );
    }

    public record ChatUser(Long id, String fullName) {}

    public record UserPage(
            List<ChatUser> items, int page, int size, boolean hasNext
    ) {}
}