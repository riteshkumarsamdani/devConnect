package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.dto.RegistrationRequest;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.DuplicateException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.UserRepository;
import com.devconnect.repository.memory.InMemoryUserRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AuthServiceTest {

    private static final String FULL_NAME = "Ada Lovelace";
    private static final String USERNAME = "ada";
    private static final String EMAIL = "ada@devconnect.local";
    private static final String PASSWORD = "correct-horse";
    private static final String HASHED_PASSWORD = "hashed-password-value";

    private InMemoryUserRepository users;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        users = new InMemoryUserRepository();
        authService = new AuthService(users, new FakePasswordHasher());
    }

    @Test
    void registerCreatesAnActiveDeveloperAccount() {
        User registered = authService.register(validRequest());

        assertEquals(Role.DEVELOPER, registered.role());
        assertTrue(registered.active());
        assertEquals(USERNAME, registered.username());
        assertEquals(EMAIL, registered.email());
        assertEquals(registered, users.findByUsername(USERNAME).orElseThrow());
    }

    @Test
    void registerStoresTheHasherOutputInsteadOfThePlainPassword() {
        User registered = authService.register(validRequest());

        assertEquals(HASHED_PASSWORD, registered.passwordHash());
        assertNotEquals(PASSWORD, registered.passwordHash());
        assertFalse(registered.passwordHash().contains(PASSWORD));
    }

    @Test
    void registerRejectsADuplicateUsernameIgnoringCase() {
        authService.register(validRequest());

        DuplicateException exception = assertThrows(
                DuplicateException.class,
                () -> authService.register(request("Grace Hopper", "ADA", "grace@devconnect.local", PASSWORD)));

        assertEquals("Username already taken", exception.getMessage());
        assertEquals(1, users.findAll().size());
    }

    @Test
    void registerRejectsADuplicateEmailIgnoringCase() {
        authService.register(validRequest());

        DuplicateException exception = assertThrows(
                DuplicateException.class,
                () -> authService.register(
                        request("Grace Hopper", "grace", "ADA@DEVCONNECT.LOCAL", PASSWORD)));

        assertEquals("Email already registered", exception.getMessage());
        assertEquals(1, users.findAll().size());
    }

    @Test
    void registerRejectsABlankFullNameWithoutSavingAUser() {
        assertRejectedBlankField(request("  ", USERNAME, EMAIL, PASSWORD), "Full name is required.");
    }

    @Test
    void registerRejectsABlankUsernameWithoutSavingAUser() {
        assertRejectedBlankField(request(FULL_NAME, "", EMAIL, PASSWORD), "Username is required.");
    }

    @Test
    void registerRejectsABlankEmailWithoutSavingAUser() {
        assertRejectedBlankField(request(FULL_NAME, USERNAME, " ", PASSWORD), "Email is required.");
    }

    @Test
    void registerRejectsABlankPasswordWithoutSavingAUser() {
        assertRejectedBlankField(request(FULL_NAME, USERNAME, EMAIL, "   "), "Password is required.");
    }

    @Test
    void registerDoesNotReportUnrelatedPersistenceFailuresAsDuplicateAccounts() {
        AuthService failingAuthService = new AuthService(new FailingSaveUserRepository(), new FakePasswordHasher());

        DataAccessException exception = assertThrows(
                DataAccessException.class, () -> failingAuthService.register(validRequest()));

        assertEquals("The user could not be saved.", exception.getMessage());
        assertFalse(exception.getMessage().contains("Username already taken"));
        assertFalse(exception.getMessage().contains("Email already registered"));
    }

    @Test
    void registerTranslatesASaveTimeUsernameConflictAfterThePreliminaryCheck() {
        AuthService racingAuthService =
                new AuthService(new SaveConflictUserRepository("username"), new FakePasswordHasher());

        DuplicateException exception = assertThrows(
                DuplicateException.class, () -> racingAuthService.register(validRequest()));

        assertEquals("Username already taken", exception.getMessage());
    }

    @Test
    void registerTranslatesASaveTimeEmailConflictAfterThePreliminaryCheck() {
        AuthService racingAuthService =
                new AuthService(new SaveConflictUserRepository("email"), new FakePasswordHasher());

        DuplicateException exception = assertThrows(
                DuplicateException.class, () -> racingAuthService.register(validRequest()));

        assertEquals("Email already registered", exception.getMessage());
    }

    @Test
    void registerPreservesPersistenceFailureWhenConflictLookupFails() {
        DataAccessException saveFailure = new DataAccessException("The user could not be saved.");
        DataAccessException lookupFailure = new DataAccessException("Username existence could not be checked.");
        AuthService failingAuthService = new AuthService(
                new LookupFailingUserRepository(saveFailure, lookupFailure), new FakePasswordHasher());

        DataAccessException exception = assertThrows(
                DataAccessException.class, () -> failingAuthService.register(validRequest()));

        assertSame(saveFailure, exception);
        assertEquals(1, exception.getSuppressed().length);
        assertSame(lookupFailure, exception.getSuppressed()[0]);
        assertFalse(exception.getMessage().contains("Username already taken"));
        assertFalse(exception.getMessage().contains("Email already registered"));
    }

    @Test
    void registerClearsTheRequestPasswordAfterSuccessfulRegistration() {
        RegistrationRequest request = validRequest();

        authService.register(request);

        assertPasswordCleared(request);
    }

    @Test
    void registerClearsTheRequestPasswordAfterValidationFailure() {
        RegistrationRequest request = request("  ", USERNAME, EMAIL, PASSWORD);

        assertThrows(ValidationException.class, () -> authService.register(request));

        assertPasswordCleared(request);
    }

    @Test
    void registerClearsTheRequestPasswordAfterPersistenceFailure() {
        RegistrationRequest request = validRequest();
        AuthService failingAuthService = new AuthService(new FailingSaveUserRepository(), new FakePasswordHasher());

        assertThrows(DataAccessException.class, () -> failingAuthService.register(request));

        assertPasswordCleared(request);
    }

    private void assertRejectedBlankField(RegistrationRequest request, String expectedMessage) {
        ValidationException exception = assertThrows(ValidationException.class, () -> authService.register(request));

        assertEquals(expectedMessage, exception.getMessage());
        assertTrue(users.findAll().isEmpty());
    }

    private static RegistrationRequest validRequest() {
        return request(FULL_NAME, USERNAME, EMAIL, PASSWORD);
    }

    private static RegistrationRequest request(String fullName, String username, String email, String password) {
        return new RegistrationRequest(fullName, username, email, password.toCharArray());
    }

    private static void assertPasswordCleared(RegistrationRequest request) {
        char[] remainingPassword = request.password();
        assertArrayEquals(new char[PASSWORD.length()], remainingPassword);
    }

    private static final class FakePasswordHasher implements PasswordHasher {

        @Override
        public String hash(char[] password) {
            return HASHED_PASSWORD;
        }

        @Override
        public boolean matches(char[] password, String encodedHash) {
            return HASHED_PASSWORD.equals(encodedHash);
        }
    }

    private static final class FailingSaveUserRepository implements UserRepository {

        @Override
        public User save(User user) {
            throw new DataAccessException("The user could not be saved.");
        }

        @Override
        public Optional<User> findById(int userId) {
            return Optional.empty();
        }

        @Override
        public Optional<User> findByUsername(String username) {
            return Optional.empty();
        }

        @Override
        public boolean existsByUsername(String username) {
            return false;
        }

        @Override
        public boolean existsByEmail(String email) {
            return false;
        }

        @Override
        public List<User> findAll() {
            return List.of();
        }

        @Override
        public void updateRole(int userId, Role role) {
            throw new NotFoundException("User " + userId + " was not found.");
        }

        @Override
        public void updateActive(int userId, boolean active) {
            throw new NotFoundException("User " + userId + " was not found.");
        }
    }

    private static final class SaveConflictUserRepository implements UserRepository {

        private final String conflictField;
        private boolean saveAttempted;

        private SaveConflictUserRepository(String conflictField) {
            this.conflictField = conflictField;
        }

        @Override
        public User save(User user) {
            saveAttempted = true;
            throw new DataAccessException("The user could not be saved.");
        }

        @Override
        public Optional<User> findById(int userId) {
            return Optional.empty();
        }

        @Override
        public Optional<User> findByUsername(String username) {
            return Optional.empty();
        }

        @Override
        public boolean existsByUsername(String username) {
            return saveAttempted && "username".equals(conflictField);
        }

        @Override
        public boolean existsByEmail(String email) {
            return saveAttempted && "email".equals(conflictField);
        }

        @Override
        public List<User> findAll() {
            return List.of();
        }

        @Override
        public void updateRole(int userId, Role role) {
            throw new NotFoundException("User " + userId + " was not found.");
        }

        @Override
        public void updateActive(int userId, boolean active) {
            throw new NotFoundException("User " + userId + " was not found.");
        }
    }

    private static final class LookupFailingUserRepository implements UserRepository {

        private final DataAccessException saveFailure;
        private final DataAccessException lookupFailure;
        private boolean saveAttempted;

        private LookupFailingUserRepository(DataAccessException saveFailure, DataAccessException lookupFailure) {
            this.saveFailure = saveFailure;
            this.lookupFailure = lookupFailure;
        }

        @Override
        public User save(User user) {
            saveAttempted = true;
            throw saveFailure;
        }

        @Override
        public Optional<User> findById(int userId) {
            return Optional.empty();
        }

        @Override
        public Optional<User> findByUsername(String username) {
            return Optional.empty();
        }

        @Override
        public boolean existsByUsername(String username) {
            if (saveAttempted) {
                throw lookupFailure;
            }
            return false;
        }

        @Override
        public boolean existsByEmail(String email) {
            return false;
        }

        @Override
        public List<User> findAll() {
            return List.of();
        }

        @Override
        public void updateRole(int userId, Role role) {
            throw new NotFoundException("User " + userId + " was not found.");
        }

        @Override
        public void updateActive(int userId, boolean active) {
            throw new NotFoundException("User " + userId + " was not found.");
        }
    }
}
