package com.devconnect.app;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.cli.ActivationFlow;
import com.devconnect.cli.AdminFlows;
import com.devconnect.cli.AllArticlesFlow;
import com.devconnect.cli.ArticleView;
import com.devconnect.cli.AuthoringFlows;
import com.devconnect.cli.CategoriesFlow;
import com.devconnect.cli.ChangePasswordFlow;
import com.devconnect.cli.ChangeRoleFlow;
import com.devconnect.cli.CreateArticleFlow;
import com.devconnect.cli.FrequentProblemsFlow;
import com.devconnect.cli.ManageCategoriesFlow;
import com.devconnect.cli.MyArticlesFlow;
import com.devconnect.cli.EditArticleFlow;
import com.devconnect.cli.MainMenuFactory;
import com.devconnect.cli.OpenArticleFlow;
import com.devconnect.cli.ReviewQueueFlow;
import com.devconnect.cli.ResetPasswordFlow;
import com.devconnect.cli.ReviewerFlows;
import com.devconnect.cli.SearchFlow;
import com.devconnect.cli.ScriptedConsoleIO;
import com.devconnect.cli.SummaryFlow;
import com.devconnect.cli.UserListFlow;
import com.devconnect.cli.VerifyArticleFlow;
import com.devconnect.cli.VersionHistoryFlow;
import com.devconnect.domain.Category;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.dto.RegistrationRequest;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.dto.SearchCriteria;
import com.devconnect.repository.CategoryRepository;
import com.devconnect.repository.SearchRepository;
import com.devconnect.repository.UserRepository;
import com.devconnect.repository.memory.ImmediateTransactionManager;
import com.devconnect.repository.memory.InMemoryArticleRepository;
import com.devconnect.repository.memory.InMemoryArticleVersionRepository;
import com.devconnect.repository.memory.InMemoryCategoryRepository;
import com.devconnect.repository.memory.InMemoryContributorRepository;
import com.devconnect.repository.memory.InMemoryEncounterRepository;
import com.devconnect.repository.memory.InMemoryRatingRepository;
import com.devconnect.repository.memory.InMemoryReportRepository;
import com.devconnect.repository.memory.InMemoryStore;
import com.devconnect.repository.memory.InMemoryTagRepository;
import com.devconnect.repository.memory.InMemoryUserRepository;
import com.devconnect.repository.memory.InMemoryVerificationRepository;
import com.devconnect.service.AccessPolicy;
import com.devconnect.service.ArticleCreationFixtures;
import com.devconnect.service.ArticleRevisionWriter;
import com.devconnect.service.ArticleService;
import com.devconnect.service.ArticleValidator;
import com.devconnect.service.AuthService;
import com.devconnect.service.CategoryService;
import com.devconnect.service.DemoDataService;
import com.devconnect.service.RatingService;
import com.devconnect.service.ReportService;
import com.devconnect.service.SearchService;
import com.devconnect.service.VerificationService;
import com.devconnect.service.PasswordHasher;
import com.devconnect.service.SessionContext;
import com.devconnect.service.UserAdminService;
import java.time.Clock;
import java.util.List;
import org.junit.jupiter.api.Test;

class ConsoleAppSmokeTest {

    private static final String PASSWORD = "correct-horse";
    private static final String DEMO_PASSWORD = "rita-demo-123";
    private static final String EXIT_OPTION = "4";
    private static final String SIGN_IN_OPTION = "1";
    private static final String LOAD_DEMO_OPTION = "3";
    private static final String SIGN_OUT_OPTION = "7";
    private static final String REVIEWER_SIGN_OUT_OPTION = "11";
    private static final String ADMIN_SIGN_OUT_OPTION = "9";

    @Test
    void runPrintsTheEntryMenuAndExitsWhenUserSelectsExit() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(EXIT_OPTION);
        SessionContext session = new SessionContext();

        consoleApp(console, authService(session), session).run();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("DevConnect"));
        assertTrue(printed.contains("Entry menu"));
        assertTrue(printed.contains("Sign in"));
        assertTrue(printed.contains("Register"));
        assertTrue(printed.contains("Load demo data"));
        assertTrue(printed.contains("Exit"));
        assertTrue(printed.contains("Goodbye."));
        assertFalse(printed.contains("Invalid option"));
        assertFalse(session.isSignedIn());
    }

    @Test
    void runRepromptsWhenUserEntersAnUnknownOption() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("9", EXIT_OPTION);
        SessionContext session = new SessionContext();

        consoleApp(console, authService(session), session).run();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Invalid option"));
        assertTrue(printed.contains("Goodbye."));
    }

    @Test
    void runPrintsGoodbyeWhenConsoleInputEnds() {
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        SessionContext session = new SessionContext();

        consoleApp(console, authService(session), session).run();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("DevConnect"));
        assertTrue(printed.contains("Goodbye."));
        assertFalse(printed.contains("Invalid option"));
    }

    @Test
    void successfulSignInShowsTheRoleMenu() {
        InMemoryUserRepository users = new InMemoryUserRepository();
        SessionContext session = new SessionContext();
        AuthService authService = new AuthService(users, new SmokePasswordHasher(), session);
        registerAda(authService);
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                SIGN_IN_OPTION, "ada", PASSWORD, SIGN_OUT_OPTION, EXIT_OPTION);

        consoleApp(console, authService, session).run();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Developer menu"));
        assertTrue(printed.contains("Search articles"));
        assertTrue(printed.contains("Create article"));
        assertTrue(printed.contains("My articles"));
        assertTrue(printed.contains("Frequently encountered problems"));
        assertTrue(printed.contains("Sign out"));
        assertFalse(printed.contains(PASSWORD));
        assertFalse(printed.contains("Review unverified articles"));
        assertFalse(printed.contains("Verify article"));
        assertFalse(printed.contains("Categories"));
        assertFalse(printed.contains("Manage categories"));
        assertFalse(printed.contains("View all users"));
        assertFalse(printed.contains("Change user role"));
        assertFalse(printed.contains("Activate or deactivate user"));
        assertFalse(printed.contains("View all articles"));
        assertFalse(printed.contains("Knowledge-base summary"));
        assertTrue(printed.contains("Goodbye."));
    }

    @Test
    void successfulReviewerSignInShowsTheReviewerMenu() {
        InMemoryUserRepository users = new InMemoryUserRepository();
        SessionContext session = new SessionContext();
        AuthService authService = new AuthService(users, new SmokePasswordHasher(), session);
        saveUser(users, "Rita Reviewer", "rita", "rita@devconnect.local", Role.REVIEWER);
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                SIGN_IN_OPTION, "rita", PASSWORD, REVIEWER_SIGN_OUT_OPTION, EXIT_OPTION);

        consoleApp(console, authService, session).run();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Reviewer menu"));
        assertTrue(printed.contains("Search articles"));
        assertTrue(printed.contains("Create article"));
        assertTrue(printed.contains("My articles"));
        assertTrue(printed.contains("Frequently encountered problems"));
        assertTrue(printed.contains("Review unverified articles"));
        assertTrue(printed.contains("Verify article"));
        assertTrue(printed.contains("Categories"));
        assertTrue(printed.contains("Knowledge-base summary"));
        assertTrue(printed.contains("Sign out"));
        assertFalse(printed.contains("Manage categories"));
        assertFalse(printed.contains("Admin menu"));
        assertFalse(printed.contains("View all users"));
        assertFalse(printed.contains("Change user role"));
        assertFalse(printed.contains("Activate or deactivate user"));
        assertFalse(printed.contains("View all articles"));
        assertFalse(session.isSignedIn());
        assertTrue(printed.contains("Goodbye."));
    }

    @Test
    void successfulAdminSignInShowsTheAdminMenu() {
        InMemoryUserRepository users = new InMemoryUserRepository();
        SessionContext session = new SessionContext();
        AuthService authService = new AuthService(users, new SmokePasswordHasher(), session);
        saveUser(users, "Ada Admin", "admin", "admin@devconnect.local", Role.ADMIN);
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                SIGN_IN_OPTION, "admin", PASSWORD, ADMIN_SIGN_OUT_OPTION, EXIT_OPTION);

        consoleApp(console, authService, session).run();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Admin menu"));
        assertTrue(printed.contains("View all users"));
        assertTrue(printed.contains("Change user role"));
        assertTrue(printed.contains("Activate or deactivate user"));
        assertTrue(printed.contains("Manage categories"));
        assertTrue(printed.contains("View all articles"));
        assertTrue(printed.contains("Knowledge-base summary"));
        assertTrue(printed.contains("Sign out"));
        assertFalse(printed.contains("Developer menu"));
        assertFalse(printed.contains("Search articles"));
        assertFalse(printed.contains("Create article"));
        assertFalse(printed.contains("My articles"));
        assertFalse(printed.contains("Frequently encountered problems"));
        assertFalse(printed.contains("Review unverified articles"));
        assertFalse(printed.contains("Verify article"));
        assertFalse(session.isSignedIn());
        assertTrue(printed.contains("Goodbye."));
    }

    @Test
    void invalidCredentialsLeaveTheUserOnTheEntryMenu() {
        InMemoryUserRepository users = new InMemoryUserRepository();
        SessionContext session = new SessionContext();
        AuthService authService = new AuthService(users, new SmokePasswordHasher(), session);
        registerAda(authService);
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                SIGN_IN_OPTION, "ada", "wrong-password", EXIT_OPTION);

        consoleApp(console, authService, session).run();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Invalid username or password"));
        assertTrue(printed.contains("Entry menu"));
        assertFalse(printed.contains("Developer menu"));
        assertFalse(session.isSignedIn());
    }

    @Test
    void deactivatedAccountLeavesTheUserOnTheEntryMenu() {
        InMemoryUserRepository users = new InMemoryUserRepository();
        SessionContext session = new SessionContext();
        AuthService authService = new AuthService(users, new SmokePasswordHasher(), session);
        User registered = registerAda(authService);
        users.updateActive(registered.id(), false);
        ScriptedConsoleIO console = new ScriptedConsoleIO(SIGN_IN_OPTION, "ada", PASSWORD, EXIT_OPTION);

        consoleApp(console, authService, session).run();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("This account is deactivated. Contact an administrator."));
        assertFalse(printed.contains("Developer menu"));
        assertFalse(session.isSignedIn());
        assertFalse(printed.contains(PASSWORD));
    }

    @Test
    void signOutClearsTheSessionAndReturnsToTheEntryMenu() {
        InMemoryUserRepository users = new InMemoryUserRepository();
        SessionContext session = new SessionContext();
        AuthService authService = new AuthService(users, new SmokePasswordHasher(), session);
        registerAda(authService);
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                SIGN_IN_OPTION, "ada", PASSWORD, SIGN_OUT_OPTION, EXIT_OPTION);

        consoleApp(console, authService, session).run();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Developer menu"));
        assertEqualsEntryMenuShownTwice(printed);
        assertFalse(session.isSignedIn());
        assertTrue(session.getCurrentUser().isEmpty());
        assertTrue(printed.contains("Goodbye."));
    }

    @Test
    void signInDoesNotPrintThePassword() {
        InMemoryUserRepository users = new InMemoryUserRepository();
        SessionContext session = new SessionContext();
        AuthService authService = new AuthService(users, new SmokePasswordHasher(), session);
        registerAda(authService);
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                SIGN_IN_OPTION, "ada", PASSWORD, SIGN_OUT_OPTION, EXIT_OPTION);

        consoleApp(console, authService, session).run();

        assertFalse(console.capturedOutput().contains(PASSWORD));
    }

    @Test
    void loadDemoDataThenSignInAsRitaShowsReviewerMenuAndExitsCleanly() {
        InMemoryUserRepository users = new InMemoryUserRepository();
        SessionContext session = new SessionContext();
        PasswordHasher passwordHasher = new DemoAwarePasswordHasher();
        AuthService authService = new AuthService(users, passwordHasher, session);
        DemoDataService demoDataService = demoDataService(users, passwordHasher);
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                LOAD_DEMO_OPTION,
                SIGN_IN_OPTION,
                "rita",
                DEMO_PASSWORD,
                REVIEWER_SIGN_OUT_OPTION,
                EXIT_OPTION);

        consoleApp(console, authService, session, demoDataService).run();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Demo users loaded: admin, rita, alice, bob."));
        assertTrue(printed.contains("Sample articles, ratings, and encounters loaded."));
        assertTrue(printed.contains("Reviewer menu"));
        assertTrue(printed.contains("Review unverified articles"));
        assertTrue(printed.contains("Sign out"));
        assertFalse(printed.contains(DEMO_PASSWORD));
        assertFalse(printed.contains("admin-demo-123"));
        assertFalse(printed.contains("alice-demo-123"));
        assertFalse(printed.contains("bob-demo-123"));
        assertFalse(session.isSignedIn());
        assertTrue(printed.contains("Goodbye."));
    }

    @Test
    void unexpectedExceptionInMenuPrintsGenericMessageWithoutLeakingDetailsAndKeepsRunning() {
        InMemoryUserRepository users = new InMemoryUserRepository();
        SessionContext session = new SessionContext();
        AuthService authService = new AuthService(users, new SmokePasswordHasher(), session);
        registerAda(authService);
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                SIGN_IN_OPTION, "ada", PASSWORD, "2", SIGN_OUT_OPTION, EXIT_OPTION);
        ArticleCreationFixtures.WiredArticles wired = ArticleCreationFixtures.wiredArticles();
        ConsoleApp app = consoleAppWithCreateCategories(
                console, authService, session, unusedDemoDataService(), wired, new FailingCategoryRepository());

        app.run();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(ConsoleApp.UNEXPECTED_ERROR_MESSAGE));
        assertFalse(printed.contains("SELECT"));
        assertFalse(printed.contains("secret-pass"));
        assertFalse(printed.contains(PASSWORD));
        assertFalse(printed.contains("IllegalStateException"));
        assertFalse(printed.contains("at com.devconnect"));
        assertTrue(printed.contains("Goodbye."));
        assertFalse(session.isSignedIn());
    }

    @Test
    void endOfInputMidCreateArticlePrintsGoodbyeWithoutSavingAnything() {
        InMemoryUserRepository users = new InMemoryUserRepository();
        SessionContext session = new SessionContext();
        AuthService authService = new AuthService(users, new SmokePasswordHasher(), session);
        registerAda(authService);
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                SIGN_IN_OPTION, "ada", PASSWORD, "2", "Nightly batch deadlock");
        ArticleCreationFixtures.WiredArticles wired = ArticleCreationFixtures.wiredArticles();
        ConsoleApp app = consoleAppWithCreateCategories(
                console, authService, session, unusedDemoDataService(), wired, wired.categories);

        app.run();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Goodbye."));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
        assertTrue(wired.articles.findAll().isEmpty());
    }

    @Test
    void unexpectedExceptionInAuthFlowPrintsGenericMessageAndKeepsRunning() {
        SessionContext session = new SessionContext();
        AuthService authService = authService(session);
        ScriptedConsoleIO console = new ScriptedConsoleIO(LOAD_DEMO_OPTION, EXIT_OPTION);
        DemoDataService demoDataService = failingLookupDemoDataService();

        consoleApp(console, authService, session, demoDataService).run();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(ConsoleApp.UNEXPECTED_ERROR_MESSAGE));
        assertFalse(printed.contains("SELECT"));
        assertFalse(printed.contains("password"));
        assertFalse(printed.contains("IllegalStateException"));
        assertFalse(printed.contains("at com.devconnect"));
        assertTrue(printed.contains("Goodbye."));
        assertFalse(session.isSignedIn());
    }

    private static void assertEqualsEntryMenuShownTwice(String printed) {
        int first = printed.indexOf("Entry menu");
        int second = printed.indexOf("Entry menu", first + "Entry menu".length());
        assertTrue(first >= 0);
        assertTrue(second > first);
    }

    private static ConsoleApp consoleApp(ScriptedConsoleIO console, AuthService authService, SessionContext session) {
        return consoleApp(console, authService, session, unusedDemoDataService());
    }

    private static ConsoleApp consoleApp(
            ScriptedConsoleIO console,
            AuthService authService,
            SessionContext session,
            DemoDataService demoDataService) {
        ArticleCreationFixtures.WiredArticles wired = ArticleCreationFixtures.wiredArticles();
        return consoleAppWithCreateCategories(
                console, authService, session, demoDataService, wired, wired.categories);
    }

    private static ConsoleApp consoleAppWithCreateCategories(
            ScriptedConsoleIO console,
            AuthService authService,
            SessionContext session,
            DemoDataService demoDataService,
            ArticleCreationFixtures.WiredArticles wired,
            CategoryRepository createArticleCategories) {
        CreateArticleFlow createArticleFlow =
                new CreateArticleFlow(
                        console,
                        wired.service,
                        new CategoryService(new AccessPolicy(), createArticleCategories));
        ArticleView articleView = new ArticleView();
        OpenArticleFlow openArticleFlow = new OpenArticleFlow(
                console,
                wired.service,
                articleView,
                new EditArticleFlow(console, wired.service),
                new VersionHistoryFlow(console, wired.service),
                wired.ratingService,
                wired.encounterService);
        SearchFlow searchFlow = new SearchFlow(
                console,
                new SearchService(new AccessPolicy(), new EmptySearchRepository()),
                new CategoryService(new AccessPolicy(), wired.categories),
                openArticleFlow);
        VerificationService verificationService = new VerificationService(
                new AccessPolicy(), wired.articles, wired.verifications, wired.transactions, Clock.systemUTC());
        VerifyArticleFlow verifyArticleFlow =
                new VerifyArticleFlow(console, wired.service, verificationService, articleView);
        ReviewQueueFlow reviewQueueFlow =
                new ReviewQueueFlow(console, verificationService, verifyArticleFlow);
        MyArticlesFlow myArticlesFlow = new MyArticlesFlow(console, wired.service, openArticleFlow);
        FrequentProblemsFlow frequentProblemsFlow =
                new FrequentProblemsFlow(
                        console,
                        wired.encounterService,
                        new CategoryService(new AccessPolicy(), wired.categories),
                        openArticleFlow);
        AuthoringFlows authoringFlows = new AuthoringFlows(
                searchFlow, createArticleFlow, openArticleFlow, myArticlesFlow, frequentProblemsFlow);
        CategoriesFlow categoriesFlow = new CategoriesFlow(
                console, new CategoryService(new AccessPolicy(), wired.categories));
        SummaryFlow summaryFlow = new SummaryFlow(
                console,
                new ReportService(new AccessPolicy(), new InMemoryReportRepository(new InMemoryStore())));
        ReviewerFlows reviewerFlows =
                new ReviewerFlows(reviewQueueFlow, verifyArticleFlow, categoriesFlow, summaryFlow);
        UserAdminService userAdminService =
                new UserAdminService(new AccessPolicy(), new InMemoryUserRepository(), new SmokePasswordHasher());
        UserListFlow userListFlow = new UserListFlow(console, userAdminService);
        ChangeRoleFlow changeRoleFlow = new ChangeRoleFlow(console, userAdminService);
        ActivationFlow activationFlow = new ActivationFlow(console, userAdminService);
        ManageCategoriesFlow manageCategoriesFlow = new ManageCategoriesFlow(
                console, new CategoryService(new AccessPolicy(), new InMemoryCategoryRepository()));
        AllArticlesFlow allArticlesFlow = new AllArticlesFlow(console, wired.service);
        ChangePasswordFlow changePasswordFlow = new ChangePasswordFlow(console, authService);
        ResetPasswordFlow resetPasswordFlow = new ResetPasswordFlow(console, userAdminService);
        AdminFlows adminFlows = new AdminFlows(
                userListFlow,
                changeRoleFlow,
                activationFlow,
                manageCategoriesFlow,
                allArticlesFlow,
                summaryFlow,
                resetPasswordFlow,
                changePasswordFlow);
        return new ConsoleApp(
                console,
                authService,
                demoDataService,
                session,
                new MainMenuFactory(console, authService, authoringFlows, reviewerFlows, adminFlows));
    }

    private static User registerAda(AuthService authService) {
        return authService.register(new RegistrationRequest(
                "Ada Lovelace", "ada", "ada@devconnect.local", PASSWORD.toCharArray()));
    }

    private static void saveUser(
            InMemoryUserRepository users, String fullName, String username, String email, Role role) {
        users.save(new User(0, fullName, username, email, "hashed-password-value", role, true));
    }

    private static AuthService authService(SessionContext session) {
        return new AuthService(new InMemoryUserRepository(), new SmokePasswordHasher(), session);
    }

    private static DemoDataService unusedDemoDataService() {
        return demoDataService(new InMemoryUserRepository(), new SmokePasswordHasher());
    }

    private static DemoDataService failingLookupDemoDataService() {
        InMemoryStore store = new InMemoryStore();
        InMemoryCategoryRepository categories = new InMemoryCategoryRepository(store);
        InMemoryTagRepository tags = new InMemoryTagRepository(store);
        InMemoryArticleRepository articles = new InMemoryArticleRepository(store);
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
                articles,
                tags,
                categories,
                articleVersions,
                verifications,
                ratings,
                encounters,
                transactions,
                new ArticleRevisionWriter(articles, articleVersions, contributors, transactions, Clock.systemUTC()), Clock.systemUTC());
        return new DemoDataService(
                new FailingLookupUserRepository(),
                new SmokePasswordHasher(),
                transactions,
                categories,
                articleService,
                new VerificationService(accessPolicy, articles, verifications, transactions, Clock.systemUTC()),
                new RatingService(accessPolicy, articles, ratings, Clock.systemUTC()),
                encounters,
                Clock.systemUTC());
    }

    private static DemoDataService demoDataService(InMemoryUserRepository users, PasswordHasher passwordHasher) {
        InMemoryStore store = new InMemoryStore();
        InMemoryCategoryRepository categories = new InMemoryCategoryRepository(store);
        categories.save(new Category(0, "SQL"));
        categories.save(new Category(0, "C++"));
        categories.save(new Category(0, "Java"));
        categories.save(new Category(0, "Git"));
        InMemoryTagRepository tags = new InMemoryTagRepository(store);
        InMemoryArticleRepository articles = new InMemoryArticleRepository(store);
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
                articles,
                tags,
                categories,
                articleVersions,
                verifications,
                ratings,
                encounters,
                transactions,
                new ArticleRevisionWriter(articles, articleVersions, contributors, transactions, Clock.systemUTC()), Clock.systemUTC());
        return new DemoDataService(
                users,
                passwordHasher,
                transactions,
                categories,
                articleService,
                new VerificationService(accessPolicy, articles, verifications, transactions, Clock.systemUTC()),
                new RatingService(accessPolicy, articles, ratings, Clock.systemUTC()),
                encounters,
                Clock.systemUTC());
    }

    private static final class SmokePasswordHasher implements PasswordHasher {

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

    private static final class DemoAwarePasswordHasher implements PasswordHasher {

        @Override
        public String hash(char[] password) {
            return "hashed-password-value";
        }

        @Override
        public boolean matches(char[] password, String encodedHash) {
            return password != null
                    && DEMO_PASSWORD.equals(new String(password))
                    && "hashed-password-value".equals(encodedHash);
        }
    }

    private static final class EmptySearchRepository implements SearchRepository {

        @Override
        public List<ArticleSummary> search(SearchCriteria criteria) {
            return List.of();
        }
    }

    private static final class FailingCategoryRepository implements CategoryRepository {

        @Override
        public Category save(Category category) {
            throw new UnsupportedOperationException();
        }

        @Override
        public java.util.Optional<Category> findById(int categoryId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public java.util.Optional<Category> findByName(String name) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<Category> findAll() {
            throw new IllegalStateException("SELECT * FROM users WHERE password='secret-pass'");
        }

        @Override
        public void rename(int categoryId, String newName) {
            throw new UnsupportedOperationException();
        }
    }

    private static final class FailingLookupUserRepository implements UserRepository {

        @Override
        public User save(User user) {
            throw new UnsupportedOperationException();
        }

        @Override
        public java.util.Optional<User> findById(int userId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public java.util.Optional<User> findDisplayById(int userId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public java.util.Optional<User> findByUsername(String username) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean existsByUsername(String username) {
            throw new IllegalStateException("SELECT password FROM users");
        }

        @Override
        public boolean existsByEmail(String email) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<User> findAll() {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<User> findAllForDisplay() {
            throw new UnsupportedOperationException();
        }

        @Override
        public void updateRole(int userId, Role role) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void updateActive(int userId, boolean active) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void updatePasswordHash(int userId, String passwordHash) {
            throw new UnsupportedOperationException();
        }

        @Override
        public int countActiveAdmins() {
            throw new UnsupportedOperationException();
        }
    }
}
