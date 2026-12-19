package ru.medanalytics.service;

import jakarta.validation.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import ru.medanalytics.domain.*;
import ru.medanalytics.dto.Api;
import ru.medanalytics.exception.ApiException;
import ru.medanalytics.repository.UserRepository;
import ru.medanalytics.security.CurrentActor;

import java.util.*;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    UserRepository users;

    @Mock
    PasswordEncoder encoder;

    @Mock
    AuditService audit;

    @Mock
    CurrentActor actor;

    @InjectMocks
    UserService service;

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void initializeValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    private User user(Long id, Role role, boolean active) {
        User user = new User();
        user.setId(id);
        user.setEmail("user" + id + "@example.org");
        user.setFullName("Пользователь");
        user.setPasswordHash("old-hash");
        user.setRole(role);
        user.setActive(active);
        user.setVersion(0);
        user.setTokenVersion(3);
        return user;
    }

    private Api.UserCreate createRequest() {
        return new Api.UserCreate(
                "Doctor@Example.org",
                "Иван Иванов",
                "StrongPassword123!",
                Role.DOCTOR
        );
    }

    private Api.UserUpdate updateRequest(
            User user, Role role, boolean active, long version
    ) {
        return new Api.UserUpdate(
                user.getEmail(),
                "Новое имя",
                role,
                active,
                version
        );
    }

    @Test
    void createNormalizesEmailAndHashesPassword() {
        when(encoder.encode(anyString())).thenReturn("encoded");

        when(users.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
            User saved = invocation.getArgument(0);
            saved.setId(10L);
            return saved;
        });

        Api.UserView result = service.create(createRequest());

        assertThat(result.id()).isEqualTo(10L);
        assertThat(result.email()).isEqualTo("doctor@example.org");
        assertThat(result.active()).isTrue();

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(users).saveAndFlush(captor.capture());

        assertThat(captor.getValue().getPasswordHash()).isEqualTo("encoded");
        verify(audit).appendEvent("USER_CREATED", "USER", 10L);
    }

    @Test
    void duplicateEmailIsRejected() {
        when(users.existsByEmail("doctor@example.org")).thenReturn(true);

        assertThatThrownBy(() -> service.create(createRequest()))
                .isInstanceOf(ApiException.class)
                .hasMessage("Email уже используется");

        verify(users, never()).saveAndFlush(any());
        verifyNoInteractions(encoder);
    }

    @Test
    void getExistingUser() {
        User user = user(2L, Role.DOCTOR, true);
        when(users.findById(2L)).thenReturn(Optional.of(user));

        assertThat(service.get(2L).id()).isEqualTo(2L);
    }

    @Test
    void getMissingUserIsRejected() {
        when(users.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(999L))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void listReturnsPagination() {
        Pageable pageable = PageRequest.of(0, 20);

        when(users.findAll(pageable)).thenReturn(
                new PageImpl<>(
                        List.of(user(2L, Role.DOCTOR, true)),
                        pageable,
                        1
                )
        );

        Api.PageView<Api.UserView> result = service.list(pageable);

        assertThat(result.items()).hasSize(1);
        assertThat(result.totalElements()).isEqualTo(1);
    }

    @Test
    void emptyListIsValid() {
        Pageable pageable = PageRequest.of(0, 20);
        when(users.findAll(pageable)).thenReturn(Page.empty(pageable));

        assertThat(service.list(pageable).items()).isEmpty();
    }

    @Test
    void updatingNameDoesNotRevokeTokens() {
        User target = user(2L, Role.DOCTOR, true);
        when(users.findById(2L)).thenReturn(Optional.of(target));

        service.update(
                2L, updateRequest(target, Role.DOCTOR, true, 0)
        );

        assertThat(target.getFullName()).isEqualTo("Новое имя");
        assertThat(target.getTokenVersion()).isEqualTo(3);
    }

    @ParameterizedTest
    @EnumSource(value = Role.class, names = {"ADMIN", "STATISTICIAN"})
    void changingRoleRevokesTokens(Role role) {
        User target = user(2L, Role.DOCTOR, true);
        when(users.findById(2L)).thenReturn(Optional.of(target));

        service.update(2L, updateRequest(target, role, true, 0));

        assertThat(target.getRole()).isEqualTo(role);
        assertThat(target.getTokenVersion()).isEqualTo(4);
    }

    @Test
    void staleVersionIsRejected() {
        User target = user(2L, Role.DOCTOR, true);
        target.setVersion(5);

        when(users.findById(2L)).thenReturn(Optional.of(target));

        assertThatThrownBy(() ->
                service.update(
                        2L, updateRequest(target, Role.DOCTOR, true, 4)
                )
        ).isInstanceOf(ApiException.class)
                .hasMessageContaining("Объект уже изменен");

        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void duplicateEmailOnUpdateIsRejected() {
        User target = user(2L, Role.DOCTOR, true);

        when(users.findById(2L)).thenReturn(Optional.of(target));
        when(users.existsByEmailAndIdNot(target.getEmail(), 2L))
                .thenReturn(true);

        assertThatThrownBy(() ->
                service.update(
                        2L, updateRequest(target, Role.DOCTOR, true, 0)
                )
        ).isInstanceOf(ApiException.class)
                .hasMessage("Email уже используется");
    }

    @Test
    void selfDemotionIsRejected() {
        User target = user(1L, Role.ADMIN, true);

        when(users.lockAdministrators()).thenReturn(List.of(target));
        when(users.findById(1L)).thenReturn(Optional.of(target));
        when(actor.optionalId()).thenReturn(1L);

        assertThatThrownBy(() ->
                service.update(
                        1L, updateRequest(target, Role.DOCTOR, true, 0)
                )
        ).isInstanceOf(ApiException.class)
                .hasMessageContaining("собственную роль");
    }

    @Test
    void lastAdminCannotBeDemotedEvenFromCli() {
        User target = user(1L, Role.ADMIN, true);

        when(users.lockAdministrators()).thenReturn(List.of(target));
        when(users.findById(1L)).thenReturn(Optional.of(target));

        assertThatThrownBy(() ->
                service.update(
                        1L, updateRequest(target, Role.DOCTOR, true, 0)
                )
        ).isInstanceOf(ApiException.class)
                .hasMessageContaining("активный администратор");
    }

    @Test
    void adminCanBeDemotedWhenAnotherActiveAdminExists() {
        User target = user(1L, Role.ADMIN, true);
        User second = user(3L, Role.ADMIN, true);

        when(users.lockAdministrators()).thenReturn(List.of(target, second));
        when(users.findById(1L)).thenReturn(Optional.of(target));

        service.update(
                1L, updateRequest(target, Role.DOCTOR, true, 0)
        );

        assertThat(target.getRole()).isEqualTo(Role.DOCTOR);
    }

    @Test
    void deactivateRevokesTokens() {
        User target = user(2L, Role.DOCTOR, true);
        when(users.findById(2L)).thenReturn(Optional.of(target));

        service.deactivate(2L);

        assertThat(target.isActive()).isFalse();
        assertThat(target.getTokenVersion()).isEqualTo(4);
        verify(audit).appendEvent("USER_DEACTIVATED", "USER", 2L);
    }

    @Test
    void repeatedDeactivationIsIdempotent() {
        User target = user(2L, Role.DOCTOR, false);
        when(users.findById(2L)).thenReturn(Optional.of(target));

        service.deactivate(2L);

        assertThat(target.getTokenVersion()).isEqualTo(3);
        verify(users, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test
    void selfDeactivationIsRejected() {
        User target = user(1L, Role.ADMIN, true);

        when(users.findById(1L)).thenReturn(Optional.of(target));
        when(actor.optionalId()).thenReturn(1L);

        assertThatThrownBy(() -> service.deactivate(1L))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("собственную учетную запись");
    }

    @Test
    void lastAdminCannotBeDeactivated() {
        User target = user(1L, Role.ADMIN, true);

        when(users.lockAdministrators()).thenReturn(List.of(target));
        when(users.findById(1L)).thenReturn(Optional.of(target));

        assertThatThrownBy(() -> service.deactivate(1L))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("активный администратор");
    }

    @Test
    void inactiveAdminDoesNotCountAsReplacement() {
        User target = user(1L, Role.ADMIN, true);
        User inactive = user(3L, Role.ADMIN, false);

        when(users.lockAdministrators()).thenReturn(List.of(target, inactive));
        when(users.findById(1L)).thenReturn(Optional.of(target));

        assertThatThrownBy(() -> service.deactivate(1L))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void passwordChangeHashesPasswordAndRevokesTokens() {
        User target = user(2L, Role.DOCTOR, true);

        when(users.findById(2L)).thenReturn(Optional.of(target));
        when(encoder.encode("NewStrongPassword123!"))
                .thenReturn("new-hash");

        service.changePassword(
                2L, new Api.PasswordChange("NewStrongPassword123!")
        );

        assertThat(target.getPasswordHash()).isEqualTo("new-hash");
        assertThat(target.getTokenVersion()).isEqualTo(4);
        verify(audit).appendEvent("PASSWORD_CHANGED", "USER", 2L);
    }

    @Test
    void passwordChangeForMissingUserIsRejected() {
        when(users.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() ->
                service.changePassword(
                        999L,
                        new Api.PasswordChange("NewStrongPassword123!")
                )
        ).isInstanceOf(ApiException.class);

        verifyNoInteractions(encoder);
    }

    static Stream<Arguments> passwordCases() {
        return Stream.of(
                Arguments.of(null, false),
                Arguments.of("", false),
                Arguments.of(" ".repeat(12), false),
                Arguments.of("a".repeat(11), false),
                Arguments.of("a".repeat(12), true),
                Arguments.of("a".repeat(72), true),
                Arguments.of("a".repeat(73), false),
                Arguments.of("ПарольДлинный123!", false)
        );
    }

    @ParameterizedTest
    @MethodSource("passwordCases")
    void passwordInputCategories(String password, boolean valid) {
        Api.UserCreate request = new Api.UserCreate(
                "doctor@example.org",
                "Иван Иванов",
                password,
                Role.DOCTOR
        );

        assertThat(validator.validate(request).isEmpty()).isEqualTo(valid);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "not-email", "a@", "@example.org"})
    void invalidEmailsAreRejected(String email) {
        Api.UserCreate request = new Api.UserCreate(
                email,
                "Иван Иванов",
                "StrongPassword123!",
                Role.DOCTOR
        );

        assertThat(validator.validate(request)).isNotEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void blankNamesAreRejected(String name) {
        Api.UserCreate request = new Api.UserCreate(
                "doctor@example.org",
                name,
                "StrongPassword123!",
                Role.DOCTOR
        );

        assertThat(validator.validate(request)).isNotEmpty();
    }

    @Test
    void missingRoleIsRejected() {
        Api.UserCreate request = new Api.UserCreate(
                "doctor@example.org",
                "Иван Иванов",
                "StrongPassword123!",
                null
        );

        assertThat(validator.validate(request)).isNotEmpty();
    }

    @Test
    void negativeUpdateVersionIsRejected() {
        Api.UserUpdate request = new Api.UserUpdate(
                "doctor@example.org",
                "Иван Иванов",
                Role.DOCTOR,
                true,
                -1L
        );

        assertThat(validator.validate(request)).isNotEmpty();
    }
}