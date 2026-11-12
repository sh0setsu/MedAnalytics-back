package ru.medanalytics.config;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import ru.medanalytics.domain.Role;
import ru.medanalytics.dto.Api;
import ru.medanalytics.repository.UserRepository;
import ru.medanalytics.service.UserOperations;

import java.util.List;

@Component
@Order(0)
@RequiredArgsConstructor
public class BootstrapAdmin implements CommandLineRunner {

    private final UserRepository users;
    private final UserOperations service;

    @Value("${app.bootstrap.email}")
    private String email;

    @Value("${app.bootstrap.password}")
    private String password;

    @Override
    public void run(String... args) {
        if (users.count() != 0) {
            return;
        }

        if (email.isBlank() || password.isBlank()) {
            throw new IllegalStateException(
                    "Empty database: configure ADMIN_EMAIL and ADMIN_PASSWORD"
            );
        }

        try {
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(
                            "bootstrap",
                            null,
                            List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
                    )
            );

            service.create(new Api.UserCreate(
                    email,
                    "Администратор",
                    password,
                    Role.ADMIN
            ));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}