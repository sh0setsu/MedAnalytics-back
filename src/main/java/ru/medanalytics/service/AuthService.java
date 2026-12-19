package ru.medanalytics.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.medanalytics.domain.User;
import ru.medanalytics.dto.Api;
import ru.medanalytics.exception.ApiException;
import ru.medanalytics.repository.UserRepository;
import ru.medanalytics.security.CurrentActor;

import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtEncoder jwtEncoder;
    private final CurrentActor actor;
    private final AuditService audit;
    private final Clock clock;
    private final String issuer;
    private final long ttl;
    private final String dummyHash;

    public AuthService(
            UserRepository users,
            PasswordEncoder encoder,
            JwtEncoder jwtEncoder,
            CurrentActor actor,
            AuditService audit,
            Clock clock,
            @Value("${app.jwt.issuer}") String issuer,
            @Value("${app.jwt.ttl-seconds}") long ttl
    ) {
        this.users = users;
        this.encoder = encoder;
        this.jwtEncoder = jwtEncoder;
        this.actor = actor;
        this.audit = audit;
        this.clock = clock;
        this.issuer = issuer;
        this.ttl = ttl;
        this.dummyHash = encoder.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public Api.TokenResponse login(Api.Login request) {
        String email = request.email().strip().toLowerCase(Locale.ROOT);
        User user = users.findByEmail(email).orElse(null);

        String hash = user == null ? dummyHash : user.getPasswordHash();
        boolean matches = encoder.matches(request.password(), hash);

        if (user == null || !matches || !user.isActive()) {
            throw new ApiException(
                    HttpStatus.UNAUTHORIZED,
                    "Неверные учетные данные"
            );
        }

        if (!user.isEmailVerified()) {
            throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "Email не подтверждён. Подтверди адрес или запроси новое письмо."
            );
        }

        Instant now = clock.instant();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(ttl))
                .id(UUID.randomUUID().toString())
                .claim("role", user.getRole().name())
                .claim("ver", user.getTokenVersion())
                .build();

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();

        String token = jwtEncoder.encode(
                JwtEncoderParameters.from(header, claims)
        ).getTokenValue();

        audit.recordAs(
                user.getId(), "LOGIN", "USER", user.getId()
        );

        return new Api.TokenResponse(
                token, "Bearer", ttl, Api.user(user)
        );
    }

    @Transactional(readOnly = true)
    @PreAuthorize("isAuthenticated()")
    public Api.UserView me() {
        return Api.user(requireCurrentUser());
    }

    @Transactional
    @PreAuthorize("isAuthenticated()")
    public void logout() {
        User user = requireCurrentUser();
        user.setTokenVersion(user.getTokenVersion() + 1);
        users.saveAndFlush(user);
        audit.appendEvent("LOGOUT_ALL_SESSIONS", "USER", user.getId());
    }

    private User requireCurrentUser() {
        return users.findById(actor.id())
                .orElseThrow(() -> ApiException.notFound("Пользователь"));
    }
}