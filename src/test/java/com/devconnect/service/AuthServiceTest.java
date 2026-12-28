package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.dto.RegistrationRequest;
import com.devconnect.exception.AuthenticationException;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class AuthServiceTest {

    private static final String FULL_NAME = "Ada Lovelace";
    private static final String USERNAME = "ada";
    private static final String EMAIL = "ada@devconnect.local";
    private static final String PASSWORD = "correct-horse";
    private static final String HASHED_PASSWORD = "hashed-password-value";

    private InMemoryUserRepository users;
    private SessionContext session;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        users = new InMemoryUserRepository();
        session = new SessionContext();
        authService = new AuthService(users, new FakePasswordHasher(), session);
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

    @ParameterizedTest
    @ValueSource(strings = {
            "ritesh@gmail.com",
            "admin@devconnect.local",
            "rita@devconnect.local",
            "name@company.co.in",
            "dev@example.org",
            "a@b.dev"
    })
    void registerAcceptsAWellFormedEmail(String email) {
        User registered = authService.register(request(FULL_NAME, USERNAME, email, PASSWORD));

        assertEquals(email, registered.email());
        assertEquals(1, users.findAll().size());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "abc@jkhaad",
            "abc@",
            "@gmail.com",
            "abc@.com",
            "abc@example.",
            "abc@a..b.com",
            "a b@c.com",
            "a@@b.com"
    })
    void registerRejectsAMalformedEmailWithoutSavingAUser(String email) {
        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> authService.register(request(FULL_NAME, USERNAME, email, PASSWORD)));

        assertEquals("Please enter a valid email address.", exception.getMessage());
        assertTrue(users.findAll().isEmpty());
        assertFalse(exception.getMessage().contains(PASSWORD));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   "})
    void registerRejectsABlankEmailWithTheRequiredEmailMessage(String email) {
        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> authService.register(request(FULL_NAME, USERNAME, email, PASSWORD)));

        assertEquals("Email is required.", exception.getMessage());
        assertTrue(users.findAll().isEmpty());
    }

    @Test
    void validateFullNameRejectsABlankValue() {
        ValidationException exception = assertThrows(
                ValidationException.class, () -> authService.validateFullName("  "));

        assertEquals("Full name is required.", exception.getMessage());
    }

    @Test
    void validateUsernameForRegistrationRejectsABlankUsername() {
        ValidationException exception = assertThrows(
                ValidationException.class, () -> authService.validateUsernameForRegistration(""));

        assertEquals("Username is required.", exception.getMessage());
    }

    @Test
    void validateUsernameForRegistrationRejectsADuplicateUsernameIgnoringCase() {
        authService.register(validRequest());

        DuplicateException exception = assertThrows(
                DuplicateException.class, () -> authService.validateUsernameForRegistration("ADA"));

        assertEquals("Username already taken", exception.getMessage());
    }

    @Test
    void validateEmailForRegistrationRejectsAMalformedEmail() {
        ValidationException exception = assertThrows(
                ValidationException.class, () -> authService.validateEmailForRegistration("abc@jkhaad"));

        assertEquals("Please enter a valid email address.", exception.getMessage());
    }

    @Test
    void validateEmailForRegistrationRejectsADuplicateEmailIgnoringCase() {
        authService.register(validRequest());

        DuplicateException exception = assertThrows(
                DuplicateException.class,
                () -> authService.validateEmailForRegistration("ADA@DEVCONNECT.LOCAL"));

        assertEquals("Email already registered", exception.getMessage());
    }

    @Test
    void validatePasswordRejectsABlankPasswordWithoutEchoingIt() {
        char[] blankPassword = "   ".toCharArray();

        ValidationException exception = assertThrows(
                ValidationException.class, () -> authService.validatePassword(blankPassword));

        assertEquals("Password is required.", exception.getMessage());
        assertFalse(exception.getMessage().contains("   "));
        assertFalse(exception.getMessage().contains(PASSWORD));
    }

    @Test
    void validatePasswordAcceptsANonBlankPassword() {
        assertDoesNotThrow(() -> authService.validatePassword(PASSWORD.toCharArray()));
    }

    @Test
    void registrationFailuresNeverIncludeThePasswordInTheErrorMessage() {
        ValidationException invalidEmail = assertThrows(
                ValidationException.class,
                () -> authService.register(request(FULL_NAME, USERNAME, "abc@jkhaad", PASSWORD)));
        authService.register(validRequest());
        DuplicateException duplicateUsername = assertThrows(
                DuplicateException.class,
                () -> authService.validateUsernameForRegistration(USERNAME));

        assertFalse(invalidEmail.getMessage().contains(PASSWORD));
        assertFalse(duplicateUsername.getMessage().contains(PASSWORD));
    }

    @Test
    void registerDoesNotReportUnrelatedPersistenceFailuresAsDuplicateAccounts() {
        AuthService failingAuthService =
                new AuthService(new FailingSaveUserRepository(), new FakePasswordHasher(), new SessionContext());

        DataAccessException exception = assertThrows(
                DataAccessException.class, () -> failingAuthService.register(validRequest()));

        assertEquals("The user could not be saved.", exception.getMessage());
        assertFalse(exception.getMessage().contains("Username already taken"));
        assertFalse(exception.getMessage().contains("Email already registered"));
    }

    @Test
    void registerTranslatesASaveTimeUsernameConflictAfterThePreliminaryCheck() {
        AuthService racingAuthService =
                new AuthService(
                        new SaveConflictUserRepository("username"),
                        new FakePasswordHasher(),
                        new SessionContext());

        DuplicateException exception = assertThrows(
                DuplicateException.class, () -> racingAuthService.register(validRequest()));

        assertEquals("Username already taken", exception.getMessage());
    }

    @Test
    void registerTranslatesASaveTimeEmailConflictAfterThePreliminaryCheck() {
        AuthService racingAuthService =
                new AuthService(
                        new SaveConflictUserRepository("email"),
                        new FakePasswordHasher(),
                        new SessionContext());

        DuplicateException exception = assertThrows(
                DuplicateException.class, () -> racingAuthService.register(validRequest()));

        assertEquals("Email already registered", exception.getMessage());
    }

    @Test
    void registerPreservesPersistenceFailureWhenConflictLookupFails() {
        DataAccessException saveFailure = new DataAccessException("The user could not be saved.");
        DataAccessException lookupFailure = new DataAccessException("Username existence could not be checked.");
        AuthService failingAuthService = new AuthService(
                new LookupFailingUserRepository(saveFailure, lookupFailure),
                new FakePasswordHasher(),
                new SessionContext());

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
        AuthService failingAuthService =
                new AuthService(new FailingSaveUserRepository(), new FakePasswordHasher(), new SessionContext());

        assertThrows(DataAccessException.class, () -> failingAuthService.register(request));

        assertPasswordCleared(request);
    }

    @Test
    void loginWithValidCredentialsOfAnActiveUserEstablishesASession() {
        User registered = authService.register(validRequest());

        User authenticated = authService.login(USERNAME, PASSWORD.toCharArray());

        assertEquals(registered, authenticated);
        assertTrue(session.isSignedIn());
        assertEquals(registered, session.getCurrentUser().orElseThrow());
        assertEquals(Role.DEVELOPER, session.getCurrentUser().orElseThrow().role());
        assertThrows(IllegalStateException.class, authenticated::passwordHash);
        assertThrows(IllegalStateException.class, () -> session.getCurrentUser().orElseThrow().passwordHash());
    }

    @Test
    void loginRetainsTheAuthenticatedUsersRole() {
        users.save(new User(
                0, "Rita Reviewer", "rita", "rita@devconnect.local", HASHED_PASSWORD, Role.REVIEWER, true));

        authService.login("rita", PASSWORD.toCharArray());

        assertEquals(Role.REVIEWER, session.getCurrentUser().orElseThrow().role());
    }

    @Test
    void loginWithAnUnknownUsernameProducesTheGenericCredentialsMessage() {
        AuthenticationException exception = assertThrows(
                AuthenticationException.class, () -> authService.login("unknown", PASSWORD.toCharArray()));

        assertEquals(AuthService.INVALID_CREDENTIALS, exception.getMessage());
        assertFalse(session.isSignedIn());
    }

    @Test
    void loginWithAWrongPasswordProducesTheGenericCredentialsMessage() {
        authService.register(validRequest());

        AuthenticationException exception = assertThrows(
                AuthenticationException.class, () -> authService.login(USERNAME, "wrong-password".toCharArray()));

        assertEquals(AuthService.INVALID_CREDENTIALS, exception.getMessage());
        assertFalse(session.isSignedIn());
    }

    @Test
    void loginUsesTheSameFailureMessageForUnknownUsernameAndWrongPassword() {
        authService.register(validRequest());

        AuthenticationException unknownUsername = assertThrows(
                AuthenticationException.class, () -> authService.login("unknown", PASSWORD.toCharArray()));
        AuthenticationException wrongPassword = assertThrows(
                AuthenticationException.class, () -> authService.login(USERNAME, "wrong-password".toCharArray()));

        assertEquals(unknownUsername.getMessage(), wrongPassword.getMessage());
        assertEquals("Invalid username or password", unknownUsername.getMessage());
    }

    @Test
    void loginWithAWrongPasswordForADeactivatedUserProducesTheGenericCredentialsMessage() {
        User registered = authService.register(validRequest());
        users.updateActive(registered.id(), false);

        AuthenticationException exception = assertThrows(
                AuthenticationException.class, () -> authService.login(USERNAME, "wrong-password".toCharArray()));

        assertEquals(AuthService.INVALID_CREDENTIALS, exception.getMessage());
        assertFalse(session.isSignedIn());
    }

    @Test
    void loginRefusesADeactivatedUserWithTheExactDeactivatedAccountMessage() {
        User registered = authService.register(validRequest());
        users.updateActive(registered.id(), false);

        AuthenticationException exception = assertThrows(
                AuthenticationException.class, () -> authService.login(USERNAME, PASSWORD.toCharArray()));

        assertEquals("This account is deactivated. Contact an administrator.", exception.getMessage());
    }

    @Test
    void loginDoesNotAddADeactivatedUserToTheSession() {
        User registered = authService.register(validRequest());
        users.updateActive(registered.id(), false);

        assertThrows(AuthenticationException.class, () -> authService.login(USERNAME, PASSWORD.toCharArray()));

        assertFalse(session.isSignedIn());
        assertTrue(session.getCurrentUser().isEmpty());
    }

    @Test
    void failedLoginDoesNotReplaceOrClearAnExistingSession() {
        User registered = authService.register(validRequest());
        authService.login(USERNAME, PASSWORD.toCharArray());

        assertThrows(AuthenticationException.class, () -> authService.login(USERNAME, "wrong-password".toCharArray()));
        assertThrows(AuthenticationException.class, () -> authService.login("unknown", PASSWORD.toCharArray()));

        assertTrue(session.isSignedIn());
        assertEquals(registered, session.getCurrentUser().orElseThrow());
    }

    @Test
    void loginVerifiesThePasswordWithThePasswordHasher() {
        RecordingPasswordHasher hasher = new RecordingPasswordHasher();
        AuthService recordingAuthService = new AuthService(users, hasher, session);
        recordingAuthService.register(validRequest());

        recordingAuthService.login(USERNAME, PASSWORD.toCharArray());

        assertTrue(hasher.matchesCalled());
        assertEquals(HASHED_PASSWORD, hasher.lastEncodedHash());
    }

    @Test
    void logoutClearsTheAuthenticatedSession() {
        authService.register(validRequest());
        authService.login(USERNAME, PASSWORD.toCharArray());

        authService.logout();

        assertFalse(session.isSignedIn());
        assertTrue(session.getCurrentUser().isEmpty());
    }

    @Test
    void changePasswordAcceptsTheNewPasswordAndKeepsTheUserSignedIn() {
        MappingPasswordHasher hasher = new MappingPasswordHasher();
        AuthService mappingAuthService = new AuthService(users, hasher, session);
        User registered = mappingAuthService.register(validRequest());
        mappingAuthService.login(USERNAME, PASSWORD.toCharArray());
        String newPassword = "new-correct-horse";
        char[] currentPassword = PASSWORD.toCharArray();
        char[] replacementPassword = newPassword.toCharArray();

        mappingAuthService.changePassword(registered, currentPassword, replacementPassword);

        assertTrue(session.isSignedIn());
        assertEquals(registered.id(), session.getCurrentUser().orElseThrow().id());
        assertArrayEquals(new char[PASSWORD.length()], currentPassword);
        assertArrayEquals(new char[newPassword.length()], replacementPassword);
        mappingAuthService.logout();
        AuthenticationException oldPasswordRejected = assertThrows(
                AuthenticationException.class, () -> mappingAuthService.login(USERNAME, PASSWORD.toCharArray()));
        assertEquals(AuthService.INVALID_CREDENTIALS, oldPasswordRejected.getMessage());
        User signedIn = mappingAuthService.login(USERNAME, newPassword.toCharArray());
        assertEquals(registered.id(), signedIn.id());
        assertFalse(users.findById(registered.id()).orElseThrow().passwordHash().contains(PASSWORD));
        assertFalse(users.findById(registered.id()).orElseThrow().passwordHash().contains(newPassword));
    }

    @Test
    void changePasswordRefusesAnUnchangedPasswordAfterTheCurrentPasswordMatches() {
        MappingPasswordHasher hasher = new MappingPasswordHasher();
        AuthService mappingAuthService = new AuthService(users, hasher, session);
        User registered = mappingAuthService.register(validRequest());
        mappingAuthService.login(USERNAME, PASSWORD.toCharArray());
        String originalHash = users.findById(registered.id()).orElseThrow().passwordHash();

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> mappingAuthService.changePassword(
                        registered, PASSWORD.toCharArray(), PASSWORD.toCharArray()));

        assertEquals(AuthService.NEW_PASSWORD_MUST_DIFFER, exception.getMessage());
        assertEquals(originalHash, users.findById(registered.id()).orElseThrow().passwordHash());
        assertFalse(exception.getMessage().contains(PASSWORD));
    }

    @Test
    void changePasswordReportsAWrongCurrentPasswordEvenWhenTheNewPasswordMatchesTheTypedCurrentPassword() {
        MappingPasswordHasher hasher = new MappingPasswordHasher();
        AuthService mappingAuthService = new AuthService(users, hasher, session);
        User registered = mappingAuthService.register(validRequest());

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> mappingAuthService.changePassword(
                        registered, "wrong-password".toCharArray(), "wrong-password".toCharArray()));

        assertEquals(AuthService.CURRENT_PASSWORD_INCORRECT, exception.getMessage());
        assertFalse(exception.getMessage().contains("wrong-password"));
    }

    @Test
    void changePasswordRefreshesTheSignedInSessionUser() {
        MappingPasswordHasher hasher = new MappingPasswordHasher();
        AuthService mappingAuthService = new AuthService(users, hasher, session);
        User registered = mappingAuthService.register(validRequest());
        mappingAuthService.login(USERNAME, PASSWORD.toCharArray());
        User before = session.getCurrentUser().orElseThrow();

        mappingAuthService.changePassword(
                registered, PASSWORD.toCharArray(), "new-correct-horse".toCharArray());

        User after = session.getCurrentUser().orElseThrow();
        String updatedHash = users.findById(registered.id()).orElseThrow().passwordHash();
        assertEquals(before.id(), after.id());
        assertThrows(IllegalStateException.class, before::passwordHash);
        assertThrows(IllegalStateException.class, after::passwordHash);
        assertFalse(after.toString().toLowerCase().contains("hash"));
        assertTrue(hasher.matches("new-correct-horse".toCharArray(), updatedHash));
        assertFalse(hasher.matches(PASSWORD.toCharArray(), updatedHash));
    }

    @Test
    void changePasswordRefusesAWrongCurrentPasswordWithoutChangingTheHash() {
        MappingPasswordHasher hasher = new MappingPasswordHasher();
        AuthService mappingAuthService = new AuthService(users, hasher, session);
        User registered = mappingAuthService.register(validRequest());
        String originalHash = users.findById(registered.id()).orElseThrow().passwordHash();

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> mappingAuthService.changePassword(
                        registered, "wrong-password".toCharArray(), "new-correct-horse".toCharArray()));

        assertEquals(AuthService.CURRENT_PASSWORD_INCORRECT, exception.getMessage());
        assertEquals(originalHash, users.findById(registered.id()).orElseThrow().passwordHash());
        assertFalse(exception.getMessage().contains(PASSWORD));
        assertFalse(exception.getMessage().contains("wrong-password"));
        assertFalse(exception.getMessage().contains("new-correct-horse"));
    }

    @Test
    void changePasswordRejectsBlankCurrentOrNewPassword() {
        MappingPasswordHasher hasher = new MappingPasswordHasher();
        AuthService mappingAuthService = new AuthService(users, hasher, session);
        User registered = mappingAuthService.register(validRequest());
        String originalHash = users.findById(registered.id()).orElseThrow().passwordHash();

        ValidationException blankCurrent = assertThrows(
                ValidationException.class,
                () -> mappingAuthService.changePassword(registered, "   ".toCharArray(), PASSWORD.toCharArray()));
        ValidationException blankNew = assertThrows(
                ValidationException.class,
                () -> mappingAuthService.changePassword(registered, PASSWORD.toCharArray(), "   ".toCharArray()));

        assertEquals("Password is required.", blankCurrent.getMessage());
        assertEquals("Password is required.", blankNew.getMessage());
        assertEquals(originalHash, users.findById(registered.id()).orElseThrow().passwordHash());
        assertFalse(blankCurrent.getMessage().contains(PASSWORD));
        assertFalse(blankNew.getMessage().contains(PASSWORD));
    }

    @Test
    void changePasswordRefusesADeactivatedUser() {
        MappingPasswordHasher hasher = new MappingPasswordHasher();
        AuthService mappingAuthService = new AuthService(users, hasher, session);
        User registered = mappingAuthService.register(validRequest());
        users.updateActive(registered.id(), false);
        String originalHash = users.findById(registered.id()).orElseThrow().passwordHash();

        AuthenticationException exception = assertThrows(
                AuthenticationException.class,
                () -> mappingAuthService.changePassword(
                        registered, PASSWORD.toCharArray(), "new-correct-horse".toCharArray()));

        assertEquals(AuthService.ACCOUNT_DEACTIVATED, exception.getMessage());
        assertEquals(originalHash, users.findById(registered.id()).orElseThrow().passwordHash());
        assertFalse(exception.getMessage().contains(PASSWORD));
        assertFalse(exception.getMessage().contains("new-correct-horse"));
    }

    @Test
    void changePasswordRejectsANullActor() {
        MappingPasswordHasher hasher = new MappingPasswordHasher();
        AuthService mappingAuthService = new AuthService(users, hasher, session);

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> mappingAuthService.changePassword(
                        null, PASSWORD.toCharArray(), "new-correct-horse".toCharArray()));

        assertEquals("User is required.", exception.getMessage());
        assertFalse(exception.getMessage().contains(PASSWORD));
    }

    @Test
    void changePasswordThrowsNotFoundForUnknownUserId() {
        MappingPasswordHasher hasher = new MappingPasswordHasher();
        AuthService mappingAuthService = new AuthService(users, hasher, session);
        User unknown = new User(
                99, FULL_NAME, USERNAME, EMAIL, hasher.hash(PASSWORD.toCharArray()), Role.DEVELOPER, true);

        NotFoundException exception = assertThrows(
                NotFoundException.class,
                () -> mappingAuthService.changePassword(
                        unknown, PASSWORD.toCharArray(), "new-correct-horse".toCharArray()));

        assertEquals("User 99 was not found.", exception.getMessage());
        assertFalse(exception.getMessage().contains(PASSWORD));
    }

    @Test
    void changePasswordFailuresNeverIncludeThePasswordInTheErrorMessage() {
        MappingPasswordHasher hasher = new MappingPasswordHasher();
        AuthService mappingAuthService = new AuthService(users, hasher, session);
        User registered = mappingAuthService.register(validRequest());

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> mappingAuthService.changePassword(
                        registered, "wrong-password".toCharArray(), "new-correct-horse".toCharArray()));

        assertFalse(exception.getMessage().contains(PASSWORD));
        assertFalse(exception.getMessage().contains("wrong-password"));
        assertFalse(exception.getMessage().contains("new-correct-horse"));
        assertFalse(exception.getMessage().contains(users.findById(registered.id()).orElseThrow().passwordHash()));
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
            return password != null
                    && PASSWORD.equals(new String(password))
                    && HASHED_PASSWORD.equals(encodedHash);
        }
    }

    private static final class RecordingPasswordHasher implements PasswordHasher {

        private boolean matchesCalled;
        private String lastEncodedHash;

        @Override
        public String hash(char[] password) {
            return HASHED_PASSWORD;
        }

        @Override
        public boolean matches(char[] password, String encodedHash) {
            matchesCalled = true;
            lastEncodedHash = encodedHash;
            return password != null
                    && PASSWORD.equals(new String(password))
                    && HASHED_PASSWORD.equals(encodedHash);
        }

        private boolean matchesCalled() {
            return matchesCalled;
        }

        private String lastEncodedHash() {
            return lastEncodedHash;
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
        public Optional<User> findDisplayById(int userId) {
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
        public List<User> findAllForDisplay() {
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

        @Override
        public void updatePasswordHash(int userId, String passwordHash) {
            throw new NotFoundException("User " + userId + " was not found.");
        }

        @Override
        public int countActiveAdmins() {
            return 0;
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
        public Optional<User> findDisplayById(int userId) {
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
        public List<User> findAllForDisplay() {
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

        @Override
        public void updatePasswordHash(int userId, String passwordHash) {
            throw new NotFoundException("User " + userId + " was not found.");
        }

        @Override
        public int countActiveAdmins() {
            return 0;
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
        public Optional<User> findDisplayById(int userId) {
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
        public List<User> findAllForDisplay() {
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

        @Override
        public void updatePasswordHash(int userId, String passwordHash) {
            throw new NotFoundException("User " + userId + " was not found.");
        }

        @Override
        public int countActiveAdmins() {
            return 0;
        }
    }
}
