package ru.medanalytics.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import ru.medanalytics.domain.*;
import ru.medanalytics.dto.Api;
import ru.medanalytics.exception.ApiException;
import ru.medanalytics.repository.UserRepository;
import ru.medanalytics.security.CurrentActor;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

@Service
@Validated
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Transactional
public class UserService implements UserOperations {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final AuditService audit;
    private final CurrentActor actor;

    @Override
    public Api.UserView create(Api.UserCreate request) {
        String email = normalizeEmail(request.email());

        if (users.existsByEmail(email)) {
            throw ApiException.conflict("Email уже используется");
        }

        User user = new User();
        user.setEmail(email);
        user.setFullName(request.fullName().strip());
        user.setPasswordHash(encoder.encode(request.password()));
        user.setRole(request.role());
        user.setActive(true);
        user.setEmailVerified(true);

        users.saveAndFlush(user);
        audit.appendEvent("USER_CREATED", "USER", user.getId());
        return Api.user(user);
    }

    @Override
    @Transactional(readOnly = true)
    public Api.UserView get(Long id) {
        return Api.user(requireUser(id));
    }

    @Override
    @Transactional(readOnly = true)
    public Api.PageView<Api.UserView> list(Pageable pageable) {
        return Api.page(users.findAll(pageable).map(Api::user));
    }

    @Override
    public Api.UserView update(Long id, Api.UserUpdate request) {
        List<User> administrators = users.lockAdministrators();

        User user = requireUser(id);
        ApiException.checkVersion(user.getVersion(), request.version());

        boolean losesAdmin = user.getRole() == Role.ADMIN
                && user.isActive()
                && (request.role() != Role.ADMIN || !request.active());

        if (Objects.equals(actor.optionalId(), id)
                && (request.role() != user.getRole()
                || request.active() != user.isActive())) {
            throw ApiException.conflict(
                    "Нельзя изменить собственную роль или активность"
            );
        }

        ensureAnotherAdmin(administrators, losesAdmin);

        String email = normalizeEmail(request.email());

        if (users.existsByEmailAndIdNot(email, id)) {
            throw ApiException.conflict("Email уже используется");
        }

        boolean emailChanged = !Objects.equals(user.getEmail(), email);
        boolean credentialsChanged = user.getRole() != request.role()
                || user.isActive() != request.active()
                || emailChanged;

        if (emailChanged) {
            user.setPendingEmail(null);
            user.setEmailVerified(true);
        }

        user.setEmail(email);
        user.setFullName(request.fullName().strip());
        user.setRole(request.role());
        user.setActive(request.active());

        if (credentialsChanged) {
            user.setTokenVersion(user.getTokenVersion() + 1);
        }

        users.saveAndFlush(user);
        audit.appendEvent("USER_UPDATED", "USER", id);

        return Api.user(user);
    }

    @Override
    public void deactivate(Long id) {
        List<User> administrators = users.lockAdministrators();
        User user = requireUser(id);

        if (Objects.equals(actor.optionalId(), id)) {
            throw ApiException.conflict(
                    "Нельзя деактивировать собственную учетную запись"
            );
        }

        if (!user.isActive()) {
            return;
        }

        ensureAnotherAdmin(
                administrators,
                user.getRole() == Role.ADMIN
        );

        user.setActive(false);
        user.setTokenVersion(user.getTokenVersion() + 1);

        users.saveAndFlush(user);
        audit.appendEvent("USER_DEACTIVATED", "USER", id);
    }

    @Override
    public void changePassword(
            Long id, Api.PasswordChange request
    ) {
        User user = requireUser(id);
        user.setPasswordHash(encoder.encode(request.password()));
        user.setTokenVersion(user.getTokenVersion() + 1);

        users.saveAndFlush(user);
        audit.appendEvent("PASSWORD_CHANGED", "USER", id);
    }

    private User requireUser(Long id) {
        return users.findById(id)
                .orElseThrow(() -> ApiException.notFound("Пользователь"));
    }

    private void ensureAnotherAdmin(
            List<User> administrators,
            boolean losesAdmin
    ) {
        long count = administrators.stream()
                .filter(User::isActive)
                .count();

        if (losesAdmin && count <= 1) {
            throw ApiException.conflict(
                    "В системе должен остаться активный администратор"
            );
        }
    }

    private String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}