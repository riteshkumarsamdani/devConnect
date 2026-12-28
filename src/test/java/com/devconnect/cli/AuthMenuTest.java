package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.dto.RegistrationRequest;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.domain.Category;
import com.devconnect.repository.UserRepository;
import com.devconnect.repository.memory.ImmediateTransactionManager;
import com.devconnect.repository.memory.InMemoryArticleRepository;
import com.devconnect.repository.memory.InMemoryArticleVersionRepository;
import com.devconnect.repository.memory.InMemoryCategoryRepository;
import com.devconnect.repository.memory.InMemoryContributorRepository;
import com.devconnect.repository.memory.InMemoryEncounterRepository;
import com.devconnect.repository.memory.InMemoryRatingRepository;
import com.devconnect.repository.memory.InMemoryStore;
import com.devconnect.repository.memory.InMemoryTagRepository;
import com.devconnect.repository.memory.InMemoryUserRepository;
import com.devconnect.repository.memory.InMemoryVerificationRepository;
import com.devconnect.service.AccessPolicy;
import com.devconnect.service.ArticleRevisionWriter;
import com.devconnect.service.ArticleService;
import com.devconnect.service.ArticleValidator;
import com.devconnect.service.AuthService;
import com.devconnect.service.DemoDataService;
import com.devconnect.service.PasswordHasher;
import com.devconnect.service.RatingService;
import com.devconnect.service.SessionContext;
import com.devconnect.service.VerificationService;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class AuthMenuTest {

    private static final String PASSWORD = "correct-horse";
    private static final String EXIT_OPTION = "4";
    private static final String SIGN_IN_OPTION = "1";
    private static final String REGISTER_OPTION = "2";
    private static final String LOAD_DEMO_OPTION = "3";

    private InMemoryArticleRepository demoArticles;

    @Test
    void showDisplaysTheSignInRegisterLoadDemoDataAndExitOptions() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(EXIT_OPTION);
        AuthMenu menu = entryMenu(console, authService(new SessionContext()));

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(AuthMenu.TITLE));
        assertTrue(printed.contains("1. " + AuthMenu.SIGN_IN_LABEL));
        assertTrue(printed.contains("2. " + AuthMenu.REGISTER_LABEL));
        assertTrue(printed.contains("3. " + AuthMenu.LOAD_DEMO_DATA_LABEL));
        assertTrue(printed.contains("4. " + AuthMenu.EXIT_LABEL));
    }

    @Test
    void registerReadsThePasswordThroughReadPasswordAndNeverPrintsIt() {
        PasswordRecordingConsoleIO console = new PasswordRecordingConsoleIO(
                REGISTER_OPTION, "Ada Lovelace", "ada", "ada@devconnect.local", PASSWORD, PASSWORD, EXIT_OPTION);
        InMemoryUserRepository users = new InMemoryUserRepository();
        SessionContext session = new SessionContext();
        AuthMenu menu = entryMenu(console, new AuthService(users, new StubPasswordHasher(), session), users);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(console.passwordWasRead());
        assertTrue(printed.contains(AuthMenu.REGISTRATION_SUCCESS));
        assertFalse(printed.contains(PASSWORD));
        assertEquals("hashed-password-value", users.findByUsername("ada").orElseThrow().passwordHash());
        assertTrue(printed.contains(AuthMenu.TITLE));
        assertEquals(2, countOccurrences(printed, AuthMenu.TITLE));
        assertFalse(session.isSignedIn());
    }

    @Test
    void successfulRegistrationReturnsToTheEntryMenu() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                REGISTER_OPTION, "Ada Lovelace", "ada", "ada@devconnect.local", PASSWORD, PASSWORD, EXIT_OPTION);
        AuthMenu menu = entryMenu(console, authService(new SessionContext()));

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(AuthMenu.REGISTRATION_SUCCESS));
        assertTrue(printed.contains("Confirm password (hidden): "));
        assertEquals(2, countOccurrences(printed, AuthMenu.TITLE));
        assertFalse(printed.contains(PASSWORD));
    }

    @Test
    void blankFullNameRetriesThenCompletesRegistrationOnTheEntryMenu() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                REGISTER_OPTION,
                "  ",
                "Ada Lovelace",
                "ada",
                "ada@devconnect.local",
                PASSWORD,
                PASSWORD,
                EXIT_OPTION);
        InMemoryUserRepository users = new InMemoryUserRepository();
        AuthMenu menu = entryMenu(
                console, new AuthService(users, new StubPasswordHasher(), new SessionContext()), users);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Full name is required."));
        assertTrue(printed.contains(AuthMenu.REGISTRATION_SUCCESS));
        assertEquals(2, countOccurrences(printed, AuthMenu.TITLE));
        assertEquals(1, users.findAll().size());
        assertFalse(printed.contains(PASSWORD));
    }

    @Test
    void duplicateUsernameKeepsTheApplicationOnTheEntryMenu() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                REGISTER_OPTION,
                "Ada Lovelace",
                "ada",
                "ada@devconnect.local",
                PASSWORD,
                PASSWORD,
                REGISTER_OPTION,
                "Ada Clone",
                "ADA",
                "grace",
                "grace@devconnect.local",
                PASSWORD,
                PASSWORD,
                EXIT_OPTION);
        AuthMenu menu = entryMenu(console, authService(new SessionContext()));

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Username already taken"));
        assertEquals(3, countOccurrences(printed, AuthMenu.TITLE));
        assertFalse(printed.contains(PASSWORD));
    }

    @Test
    void passwordIsNotPrintedWhenRegistrationFails() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                REGISTER_OPTION, "Ada Lovelace", "ada", "ada@devconnect.local", PASSWORD, PASSWORD, EXIT_OPTION);
        AuthService failingAuthService = new AuthService(
                new FailingSaveUserRepository(), new StubPasswordHasher(), new SessionContext());
        AuthMenu menu = entryMenu(console, failingAuthService);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("The user could not be saved."));
        assertFalse(printed.contains(PASSWORD));
        assertEquals(2, countOccurrences(printed, AuthMenu.TITLE));
        assertFalse(printed.contains(AuthMenu.REGISTRATION_SUCCESS));
    }

    @Test
    void successfulSignInLeavesTheEntryMenu() {
        InMemoryUserRepository users = new InMemoryUserRepository();
        SessionContext session = new SessionContext();
        AuthService authService = new AuthService(users, new StubPasswordHasher(), session);
        authService.register(registrationRequest());
        ScriptedConsoleIO console = new ScriptedConsoleIO(SIGN_IN_OPTION, "ada", PASSWORD);
        AuthMenu menu = entryMenu(console, authService, users);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(session.isSignedIn());
        assertEquals("ada", session.getCurrentUser().orElseThrow().username());
        assertEquals(1, countOccurrences(printed, AuthMenu.TITLE));
        assertFalse(printed.contains(PASSWORD));
    }

    @Test
    void invalidCredentialsLeaveTheUserOnTheEntryMenu() {
        InMemoryUserRepository users = new InMemoryUserRepository();
        SessionContext session = new SessionContext();
        AuthService authService = new AuthService(users, new StubPasswordHasher(), session);
        authService.register(registrationRequest());
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                SIGN_IN_OPTION, "ada", "wrong-password", EXIT_OPTION);
        AuthMenu menu = entryMenu(console, authService, users);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Invalid username or password"));
        assertEquals(2, countOccurrences(printed, AuthMenu.TITLE));
        assertFalse(session.isSignedIn());
        assertFalse(printed.contains("wrong-password"));
        assertFalse(printed.contains(PASSWORD));
    }

    @Test
    void unknownUsernameLeavesTheUserOnTheEntryMenuWithTheSameFailureMessage() {
        SessionContext session = new SessionContext();
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                SIGN_IN_OPTION, "unknown", PASSWORD, EXIT_OPTION);
        AuthMenu menu = entryMenu(console, authService(session));

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Invalid username or password"));
        assertEquals(2, countOccurrences(printed, AuthMenu.TITLE));
        assertFalse(session.isSignedIn());
        assertFalse(printed.contains(PASSWORD));
    }

    @Test
    void deactivatedAccountLeavesTheUserOnTheEntryMenu() {
        InMemoryUserRepository users = new InMemoryUserRepository();
        SessionContext session = new SessionContext();
        AuthService authService = new AuthService(users, new StubPasswordHasher(), session);
        User registered = authService.register(registrationRequest());
        users.updateActive(registered.id(), false);
        ScriptedConsoleIO console = new ScriptedConsoleIO(SIGN_IN_OPTION, "ada", PASSWORD, EXIT_OPTION);
        AuthMenu menu = entryMenu(console, authService, users);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("This account is deactivated. Contact an administrator."));
        assertEquals(2, countOccurrences(printed, AuthMenu.TITLE));
        assertFalse(session.isSignedIn());
        assertFalse(printed.contains(PASSWORD));
    }

    @Test
    void signInReadsThePasswordThroughReadPasswordAndNeverPrintsIt() {
        PasswordRecordingConsoleIO console = new PasswordRecordingConsoleIO(
                SIGN_IN_OPTION, "ada", PASSWORD);
        InMemoryUserRepository users = new InMemoryUserRepository();
        SessionContext session = new SessionContext();
        AuthService authService = new AuthService(users, new StubPasswordHasher(), session);
        authService.register(registrationRequest());
        AuthMenu menu = entryMenu(console, authService, users);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(console.passwordWasRead());
        assertFalse(printed.contains(PASSWORD));
        assertFalse(printed.contains("Confirm password (hidden): "));
        assertTrue(session.isSignedIn());
    }

    @Test
    void blankFullNameIsRepromptedBeforeUsernameIsAsked() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                REGISTER_OPTION,
                "  ",
                "Ada Lovelace",
                "ada",
                "ada@devconnect.local",
                PASSWORD,
                PASSWORD,
                EXIT_OPTION);
        AuthMenu menu = entryMenu(console, authService(new SessionContext()));

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Full name is required."));
        assertTrue(printed.indexOf("Full name is required.") < printed.indexOf("Username: "));
        assertTrue(printed.contains(AuthMenu.REGISTRATION_SUCCESS));
        assertFalse(printed.contains(PASSWORD));
    }

    @Test
    void duplicateUsernameIsRejectedBeforeEmailIsAsked() {
        InMemoryUserRepository users = new InMemoryUserRepository();
        SessionContext session = new SessionContext();
        AuthService authService = new AuthService(users, new StubPasswordHasher(), session);
        authService.register(registrationRequest());
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                REGISTER_OPTION,
                "Grace Hopper",
                "ADA",
                "grace",
                "grace@devconnect.local",
                PASSWORD,
                PASSWORD,
                EXIT_OPTION);
        AuthMenu menu = entryMenu(console, authService, users);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Username already taken"));
        assertTrue(printed.indexOf("Username already taken") < printed.indexOf("Email: "));
        assertTrue(printed.contains(AuthMenu.REGISTRATION_SUCCESS));
        assertEquals("grace", users.findByUsername("grace").orElseThrow().username());
        assertFalse(printed.contains(PASSWORD));
    }

    @Test
    void invalidEmailIsRejectedBeforePasswordIsAsked() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                REGISTER_OPTION,
                "Ada Lovelace",
                "ada",
                "abc@jkhaad",
                "ada@devconnect.local",
                PASSWORD,
                PASSWORD,
                EXIT_OPTION);
        AuthMenu menu = entryMenu(console, authService(new SessionContext()));

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Please enter a valid email address."));
        assertTrue(printed.indexOf("Please enter a valid email address.") < printed.indexOf("Password (hidden): "));
        assertTrue(printed.contains(AuthMenu.REGISTRATION_SUCCESS));
        assertFalse(printed.contains(PASSWORD));
    }

    @Test
    void duplicateEmailIsRejectedBeforePasswordIsAsked() {
        InMemoryUserRepository users = new InMemoryUserRepository();
        SessionContext session = new SessionContext();
        AuthService authService = new AuthService(users, new StubPasswordHasher(), session);
        authService.register(registrationRequest());
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                REGISTER_OPTION,
                "Grace Hopper",
                "grace",
                "ADA@DEVCONNECT.LOCAL",
                "grace@devconnect.local",
                PASSWORD,
                PASSWORD,
                EXIT_OPTION);
        AuthMenu menu = entryMenu(console, authService, users);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Email already registered"));
        assertTrue(printed.indexOf("Email already registered") < printed.indexOf("Password (hidden): "));
        assertTrue(printed.contains(AuthMenu.REGISTRATION_SUCCESS));
        assertEquals("grace", users.findByUsername("grace").orElseThrow().username());
        assertFalse(printed.contains(PASSWORD));
    }

    @Test
    void blankPasswordRepromptsPasswordBeforeConfirmPassword() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                REGISTER_OPTION,
                "Ada Lovelace",
                "ada",
                "ada@devconnect.local",
                "  ",
                PASSWORD,
                PASSWORD,
                EXIT_OPTION);
        InMemoryUserRepository users = new InMemoryUserRepository();
        AuthMenu menu = entryMenu(
                console, new AuthService(users, new StubPasswordHasher(), new SessionContext()), users);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Password is required."));
        assertTrue(printed.indexOf("Password is required.") < printed.indexOf("Confirm password (hidden): "));
        assertEquals(2, countOccurrences(printed, "Password (hidden): "));
        assertEquals(1, countOccurrences(printed, "Confirm password (hidden): "));
        assertTrue(printed.contains(AuthMenu.REGISTRATION_SUCCESS));
        assertFalse(printed.contains(PASSWORD));
    }

    @Test
    void cancelAtTheSignInUsernamePromptReturnsToTheEntryMenu() {
        InMemoryUserRepository users = new InMemoryUserRepository();
        SessionContext session = new SessionContext();
        AuthService authService = new AuthService(users, new StubPasswordHasher(), session);
        authService.register(registrationRequest());
        ScriptedConsoleIO console = new ScriptedConsoleIO(SIGN_IN_OPTION, "/cancel", EXIT_OPTION);
        AuthMenu menu = entryMenu(console, authService, users);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(InputCancel.FLOW_CANCEL_HINT));
        assertTrue(printed.contains(InputCancel.CANCELLED_MESSAGE));
        assertEquals(2, countOccurrences(printed, AuthMenu.TITLE));
        assertFalse(session.isSignedIn());
        assertFalse(printed.contains("Password (hidden): "));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void backAtTheSignInPasswordPromptReturnsToTheEntryMenu() {
        InMemoryUserRepository users = new InMemoryUserRepository();
        SessionContext session = new SessionContext();
        AuthService authService = new AuthService(users, new StubPasswordHasher(), session);
        authService.register(registrationRequest());
        ScriptedConsoleIO console = new ScriptedConsoleIO(SIGN_IN_OPTION, "ada", "/back", EXIT_OPTION);
        AuthMenu menu = entryMenu(console, authService, users);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(InputCancel.FLOW_CANCEL_HINT));
        assertTrue(printed.contains(InputCancel.CANCELLED_MESSAGE));
        assertEquals(2, countOccurrences(printed, AuthMenu.TITLE));
        assertFalse(session.isSignedIn());
        assertFalse(printed.contains("Invalid username or password"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void cancelAtTheRegistrationFullNamePromptReturnsToTheEntryMenu() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(REGISTER_OPTION, "/cancel", EXIT_OPTION);
        InMemoryUserRepository users = new InMemoryUserRepository();
        AuthMenu menu = entryMenu(
                console, new AuthService(users, new StubPasswordHasher(), new SessionContext()), users);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(InputCancel.FLOW_CANCEL_HINT));
        assertTrue(printed.contains(InputCancel.CANCELLED_MESSAGE));
        assertFalse(printed.contains(AuthMenu.REGISTRATION_SUCCESS));
        assertEquals(2, countOccurrences(printed, AuthMenu.TITLE));
        assertTrue(users.findAll().isEmpty());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void cancelAtTheRegistrationPasswordPromptReturnsToTheEntryMenu() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                REGISTER_OPTION,
                "Ada Lovelace",
                "ada",
                "ada@devconnect.local",
                "/cancel",
                EXIT_OPTION);
        InMemoryUserRepository users = new InMemoryUserRepository();
        AuthMenu menu = entryMenu(
                console, new AuthService(users, new StubPasswordHasher(), new SessionContext()), users);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(InputCancel.CANCELLED_MESSAGE));
        assertFalse(printed.contains(AuthMenu.REGISTRATION_SUCCESS));
        assertEquals(2, countOccurrences(printed, AuthMenu.TITLE));
        assertTrue(users.findAll().isEmpty());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void passwordMismatchRepromptsPasswordAndConfirmPasswordThenSucceeds() {
        String mismatchedConfirm = "mismatch-secret";
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                REGISTER_OPTION,
                "Ada Lovelace",
                "ada",
                "ada@devconnect.local",
                PASSWORD,
                mismatchedConfirm,
                PASSWORD,
                PASSWORD,
                EXIT_OPTION);
        InMemoryUserRepository users = new InMemoryUserRepository();
        AuthMenu menu = entryMenu(
                console, new AuthService(users, new StubPasswordHasher(), new SessionContext()), users);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Passwords do not match."));
        assertEquals(2, countOccurrences(printed, "Password (hidden): "));
        assertEquals(2, countOccurrences(printed, "Confirm password (hidden): "));
        assertTrue(printed.contains(AuthMenu.REGISTRATION_SUCCESS));
        assertEquals(1, users.findAll().size());
        assertFalse(printed.contains(PASSWORD));
        assertFalse(printed.contains(mismatchedConfirm));
    }

    @Test
    void loadDemoDataDisplaysCreatedUsernamesAndReturnsToEntryMenu() {
        InMemoryUserRepository users = new InMemoryUserRepository();
        SessionContext session = new SessionContext();
        ScriptedConsoleIO console = new ScriptedConsoleIO(LOAD_DEMO_OPTION, EXIT_OPTION);
        AuthMenu menu = entryMenu(console, authService(users, session), users);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Demo users loaded: admin, rita, alice, bob."));
        assertTrue(printed.contains(AuthMenu.DEMO_ARTICLES_LOADED_MESSAGE));
        assertFalse(printed.contains("admin-demo-123"));
        assertFalse(printed.contains("rita-demo-123"));
        assertFalse(printed.contains("alice-demo-123"));
        assertFalse(printed.contains("bob-demo-123"));
        assertEquals(2, countOccurrences(printed, AuthMenu.TITLE));
        assertEquals(4, users.findAll().size());
        assertEquals(4, demoArticles.findAll().size());
        assertFalse(session.isSignedIn());
    }

    @Test
    void repeatedLoadDemoDataDisplaysAlreadyLoadedMessageAndReturnsToEntryMenu() {
        InMemoryUserRepository users = new InMemoryUserRepository();
        SessionContext session = new SessionContext();
        ScriptedConsoleIO console = new ScriptedConsoleIO(LOAD_DEMO_OPTION, LOAD_DEMO_OPTION, EXIT_OPTION);
        AuthMenu menu = entryMenu(console, authService(users, session), users);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Demo users loaded: admin, rita, alice, bob."));
        assertTrue(printed.contains(AuthMenu.DEMO_ARTICLES_LOADED_MESSAGE));
        assertTrue(printed.contains("Demo data is already loaded"));
        assertEquals(3, countOccurrences(printed, AuthMenu.TITLE));
        assertEquals(4, users.findAll().size());
        assertEquals(4, demoArticles.findAll().size());
        assertFalse(printed.contains("admin-demo-123"));
        assertFalse(session.isSignedIn());
    }

    private static AuthService authService(SessionContext session) {
        return authService(new InMemoryUserRepository(), session);
    }

    private static AuthService authService(InMemoryUserRepository users, SessionContext session) {
        return new AuthService(users, new StubPasswordHasher(), session);
    }

    private AuthMenu entryMenu(ConsoleIO console, AuthService authService) {
        return entryMenu(console, authService, new InMemoryUserRepository());
    }

    private AuthMenu entryMenu(ConsoleIO console, AuthService authService, InMemoryUserRepository users) {
        return new AuthMenu(console, authService, demoDataService(users));
    }

    private DemoDataService demoDataService(InMemoryUserRepository users) {
        InMemoryStore store = new InMemoryStore();
        InMemoryCategoryRepository categories = new InMemoryCategoryRepository(store);
        categories.save(new Category(0, "SQL"));
        categories.save(new Category(0, "C++"));
        categories.save(new Category(0, "Java"));
        categories.save(new Category(0, "Git"));
        InMemoryTagRepository tags = new InMemoryTagRepository(store);
        demoArticles = new InMemoryArticleRepository(store);
        InMemoryArticleVersionRepository articleVersions = new InMemoryArticleVersionRepository(store);
        InMemoryContributorRepository contributors = new InMemoryContributorRepository(store);
        InMemoryVerificationRepository verifications = new InMemoryVerificationRepository(store);
        InMemoryRatingRepository ratings = new InMemoryRatingRepository(store);
        InMemoryEncounterRepository encounters = new InMemoryEncounterRepository(store);
        ImmediateTransactionManager transactions = new ImmediateTransactionManager();
        AccessPolicy accessPolicy = new AccessPolicy();
        ArticleService articleService = new ArticleService(
                accessPolicy,
                new ArticleValidator(categories),
                demoArticles,
                tags,
                categories,
                articleVersions,
                verifications,
                ratings,
                encounters,
                transactions,
                new ArticleRevisionWriter(demoArticles, articleVersions, contributors, transactions, Clock.systemUTC()), Clock.systemUTC());
        return new DemoDataService(
                users,
                new StubPasswordHasher(),
                transactions,
                categories,
                articleService,
                new VerificationService(accessPolicy, demoArticles, verifications, transactions, Clock.systemUTC()),
                new RatingService(accessPolicy, demoArticles, ratings, Clock.systemUTC()),
                encounters,
                Clock.systemUTC());
    }

    private static RegistrationRequest registrationRequest() {
        return new RegistrationRequest(
                "Ada Lovelace", "ada", "ada@devconnect.local", PASSWORD.toCharArray());
    }

    private static int countOccurrences(String text, String fragment) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(fragment, index)) >= 0) {
            count++;
            index += fragment.length();
        }
        return count;
    }

    private static final class StubPasswordHasher implements PasswordHasher {

        @Override
        public String hash(char[] password) {
            return "hashed-password-value";
        }

        @Override
        public boolean matches(char[] password, String encodedHash) {
            return password != null
                    && PASSWORD.equals(new String(password))
                    && "hashed-password-value".equals(encodedHash);
        }
    }

    private static final class PasswordRecordingConsoleIO implements ConsoleIO {

        private final ScriptedConsoleIO delegate;
        private boolean passwordWasRead;

        private PasswordRecordingConsoleIO(String... inputs) {
            this.delegate = new ScriptedConsoleIO(inputs);
        }

        @Override
        public void print(String message) {
            delegate.print(message);
        }

        @Override
        public void printPrompt(String prompt) {
            delegate.printPrompt(prompt);
        }

        @Override
        public String readLine() {
            return delegate.readLine();
        }

        @Override
        public String readPassword(String prompt) {
            passwordWasRead = true;
            return delegate.readPassword(prompt);
        }

        private String capturedOutput() {
            return delegate.capturedOutput();
        }

        private boolean passwordWasRead() {
            return passwordWasRead;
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
}
