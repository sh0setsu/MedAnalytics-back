package ru.medanalytics.account;

import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.medanalytics.domain.Role;
import ru.medanalytics.domain.User;
import ru.medanalytics.repository.UserRepository;
import ru.medanalytics.security.CurrentActor;
import ru.medanalytics.service.AuditService;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;

import static ru.medanalytics.exception.ApiException.*;

@Service
@RequiredArgsConstructor
@Transactional
public class AccountService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String REGISTER_KIND = "REGISTER";

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JdbcClient jdbc;
    private final CurrentActor actor;
    private final AuditService audit;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    public AccountApi.RegisterResponse register(AccountApi.Register request) {
        String email = normalize(request.email());
        if (users.existsByEmail(email)) {
            throw conflict("Email уже используется");
        }

        User user = new User();
        user.setEmail(email);
        user.setFullName(request.fullName().strip());
        user.setPasswordHash(encoder.encode(request.password()));
        user.setRole(Role.DOCTOR);
        user.setActive(true);
        user.setEmailVerified(false);
        users.saveAndFlush(user);

        issue(user, REGISTER_KIND, email);
        audit.appendEvent("ACCOUNT_REGISTERED", "USER", user.getId());
        return new AccountApi.RegisterResponse(
                email, "Проверь почту для подтверждения адреса."
        );
    }

    public void resend(String rawEmail) {
        String email = normalize(rawEmail);

        // Для нового адреса ищем только однозначное совпадение.
        var ids = jdbc.sql("""
            SELECT id FROM app_user
            WHERE active AND (
                (email = :email AND NOT email_verified)
                OR pending_email = :email
            )
            ORDER BY id
            LIMIT 2
            """).param("email", email).query(Long.class).list();

        if (ids.size() != 1) {
            return;
        }

        users.lockById(ids.getFirst()).filter(User::isActive).ifPresent(user -> {
            if (email.equals(user.getEmail()) && !user.isEmailVerified()) {
                issue(user, REGISTER_KIND, email);
            } else if (email.equals(user.getPendingEmail())) {
                issue(user, "CHANGE", email);
            }
        });
    }

    public AccountApi.Verified verify(String token) {
        String hash = hash(token);

        // Сначала находим владельца, затем блокируем пользователя.
        // Выдача и погашение токенов одного пользователя сериализованы.
        long userId = jdbc.sql("""
            SELECT user_id FROM email_verification_tokens WHERE token_hash = :hash
            """).param("hash", hash).query(Long.class).optional()
                .orElseThrow(InvalidToken::new);

        User user = users.lockById(userId).filter(User::isActive)
                .orElseThrow(InvalidToken::new);

        var entry = jdbc.sql("""
            SELECT id, kind, new_email
            FROM email_verification_tokens
            WHERE token_hash = :hash AND used_at IS NULL AND expires_at > :now
            """).param("hash", hash).param("now", now())
                .query((rs, row) -> new Verification(
                        rs.getLong("id"), rs.getString("kind"), rs.getString("new_email")
                )).optional().orElseThrow(InvalidToken::new);

        if (REGISTER_KIND.equals(entry.kind())) {
            if (user.isEmailVerified()) {
                throw new InvalidToken();
            }
        } else {
            if (!entry.newEmail().equals(user.getPendingEmail())) {
                throw new InvalidToken();
            }
            if (users.existsByEmailAndIdNot(entry.newEmail(), user.getId())) {
                throw conflict("Этот email уже используется");
            }
            user.setEmail(entry.newEmail());
            user.setPendingEmail(null);
            user.setTokenVersion(user.getTokenVersion() + 1);
        }

        user.setEmailVerified(true);
        users.saveAndFlush(user);
        jdbc.sql("UPDATE email_verification_tokens SET used_at = :now WHERE id = :id")
                .param("now", now()).param("id", entry.id()).update();
        audit.recordAs(userId, "EMAIL_VERIFIED", "USER", userId);

        return new AccountApi.Verified(user.getEmail(), true);
    }

    @Transactional(readOnly = true)
    public AccountApi.Profile me() {
        return profile(users.findById(actor.id())
                .orElseThrow(() -> notFound("Пользователь")));
    }

    public AccountApi.Profile update(AccountApi.UpdateProfile request) {
        User user = lockCurrent();
        String email = normalize(request.email());

        if (!email.equals(user.getEmail()) && !email.equals(user.getPendingEmail())) {
            if (users.existsByEmailAndIdNot(email, user.getId())) {
                throw conflict("Email уже используется");
            }
            user.setPendingEmail(email);
            issue(user, "CHANGE", email);
        }

        user.setFullName(request.fullName().strip());
        users.saveAndFlush(user);
        audit.appendEvent("PROFILE_UPDATED", "USER", user.getId());
        return profile(user);
    }

    public void language(String language) {
        User user = lockCurrent();
        user.setLanguage(language);
    }

    private User lockCurrent() {
        return users.lockById(actor.id()).filter(User::isActive)
                .orElseThrow(() -> notFound("Пользователь"));
    }

    private AccountApi.Profile profile(User user) {
        boolean hasAvatar = jdbc.sql("""
            SELECT avatar_data IS NOT NULL FROM app_user WHERE id = :id
            """).param("id", user.getId()).query(Boolean.class).single();

        return new AccountApi.Profile(
                user.getId(), user.getEmail(), user.getFullName(), user.getRole(),
                user.isActive(), user.isEmailVerified(), user.getPendingEmail(),
                hasAvatar, hasAvatar ? avatarUrl(user.getId()) : null,
                user.getLanguage(), user.getVersion()
        );
    }

    static String avatarUrl(long id) {
        return "/api/v1/users/" + id + "/avatar";
    }

    private void issue(User user, String kind, String destination) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        OffsetDateTime now = now();

        jdbc.sql("""
            UPDATE email_verification_tokens
            SET used_at = :now
            WHERE user_id = :id AND kind = :kind AND used_at IS NULL
            """).param("now", now).param("id", user.getId()).param("kind", kind)
                .update();

        jdbc.sql("""
            INSERT INTO email_verification_tokens
                (token_hash, user_id, new_email, kind, expires_at)
            VALUES (
                :hash, :id,
                CASE WHEN :kind = 'CHANGE' THEN :destination ELSE NULL END,
                :kind, :expires
            )
            """).param("hash", hash(token)).param("id", user.getId())
                .param("destination", destination).param("kind", kind)
                .param("expires", now.plusHours(24)).update();

        events.publishEvent(new VerificationMail.Send(destination, token));
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }

    private static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    private static String hash(String token) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private record Verification(long id, String kind, String newEmail) {}

    public static final class InvalidToken extends RuntimeException {}
}