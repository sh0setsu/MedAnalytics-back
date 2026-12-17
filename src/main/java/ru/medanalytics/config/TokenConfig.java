package ru.medanalytics.config;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.*;
import ru.medanalytics.repository.UserRepository;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

@Configuration
public class TokenConfig {

    @Bean
    SecretKey jwtKey(@Value("${app.jwt.secret}") String secret) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);

        if (bytes.length < 32) {
            throw new IllegalStateException(
                    "JWT_SECRET must contain at least 32 bytes"
            );
        }

        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey key) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    @Bean
    JwtDecoder jwtDecoder(
            SecretKey key,
            UserRepository users,
            @Value("${app.jwt.issuer}") String issuer
    ) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder
                .withSecretKey(key)
                .macAlgorithm(
                        org.springframework.security.oauth2.jose.jws
                                .MacAlgorithm.HS256
                )
                .build();

        OAuth2TokenValidator<Jwt> accountValidator = jwt -> {
            try {
                long id = Long.parseLong(jwt.getSubject());
                Number version = jwt.getClaim("ver");
                String role = jwt.getClaimAsString("role");

                boolean valid = users.findById(id)
                        .filter(u -> u.isActive()
                                && u.isEmailVerified()
                                && version != null
                                && u.getTokenVersion() == version.longValue()
                                && u.getRole().name().equals(role))
                        .isPresent();

                if (valid) {
                    return OAuth2TokenValidatorResult.success();
                }
            } catch (IllegalArgumentException | ClassCastException ex) {
                // Неверный формат claims — токен отклоняется.
            }

            return OAuth2TokenValidatorResult.failure(
                    new OAuth2Error(
                            "invalid_token",
                            "Token is invalid or revoked",
                            null
                    )
            );
        };

        decoder.setJwtValidator(
                new DelegatingOAuth2TokenValidator<>(
                        JwtValidators.createDefaultWithIssuer(issuer),
                        accountValidator
                )
        );

        return decoder;
    }
}