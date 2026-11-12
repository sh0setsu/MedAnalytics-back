package com.medanalytics.config;

import com.medanalytics.domain.AppUser;
import com.medanalytics.domain.Role;
import com.medanalytics.repository.AppUserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@Profile("dev")
@RequiredArgsConstructor
public class DevDataInitializer implements CommandLineRunner {

    private final AppUserRepository users;
    private final PasswordEncoder encoder;

    @Override
    public void run(String... args) {
        if (users.count() > 0) return;
        create("admin", "admin123", Role.ADMIN);
        create("doctor", "doctor123", Role.DOCTOR);
        create("stat", "stat123", Role.STATISTICIAN);
        log.warn("Созданы DEV-пользователи admin/doctor/stat. Не использовать в продакшене!");
    }

    private void create(String username, String password, Role role) {
        AppUser u = new AppUser();
        u.setUsername(username);
        u.setPasswordHash(encoder.encode(password));
        u.setRole(role);
        users.save(u);
    }
}