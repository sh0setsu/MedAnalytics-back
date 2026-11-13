package ru.medanalytics.service;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.data.domain.Pageable;
import ru.medanalytics.dto.Api;

public interface UserOperations {

    Api.UserView create(@Valid Api.UserCreate request);

    Api.UserView get(@Positive Long id);

    Api.PageView<Api.UserView> list(Pageable pageable);

    Api.UserView update(
            @Positive Long id,
            @Valid Api.UserUpdate request
    );

    void deactivate(@Positive Long id);

    void changePassword(
            @Positive Long id,
            @Valid Api.PasswordChange request
    );
}