package ru.medanalytics.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import ru.medanalytics.exception.ApiException;

@Component
public class CurrentActor {

    public Long optionalId() {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication instanceof JwtAuthenticationToken jwt) {
            return Long.valueOf(jwt.getToken().getSubject());
        }

        // Доверенные локальные операции bootstrap / CLI.
        return null;
    }

    public Long id() {
        Long id = optionalId();

        if (id == null) {
            throw ApiException.forbidden();
        }

        return id;
    }
}