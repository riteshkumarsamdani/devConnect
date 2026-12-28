package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.exception.ValidationException;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.dto.SearchCriteria;
import com.devconnect.repository.SearchRepository;
import com.devconnect.repository.memory.InMemoryUserRepository;
import com.devconnect.repository.memory.InMemoryCategoryRepository;
import com.devconnect.service.AccessPolicy;
import com.devconnect.service.ArticleCreationFixtures;
import com.devconnect.repository.memory.InMemoryReportRepository;
import com.devconnect.repository.memory.InMemoryStore;
import com.devconnect.service.CategoryService;
import com.devconnect.service.ReportService;
import com.devconnect.service.SearchService;
import com.devconnect.service.ArticleCreationFixtures.WiredArticles;
import com.devconnect.service.AuthService;
import com.devconnect.service.PasswordHasher;
import com.devconnect.service.SessionContext;
import com.devconnect.service.UserAdminService;
import com.devconnect.service.VerificationService;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MainMenuFactoryTest {

    private static final String SIGN_OUT_OPTION = "7";
    private static final String REVIEWER_SIGN_OUT_OPTION = "11";
    private static final String ADMIN_SIGN_OUT_OPTION = "9";

    private MainMenuFactory factory;

    @BeforeEach
    void setUp() {
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        AuthService authService = authService(new SessionContext());
        factory = new MainMenuFactory(
                console,
                authService,
                authoringFlows(console),
                reviewerFlows(console),
                adminFlows(console),
                new ChangePasswordFlow(console, authService));
    }

    @Test
    void developerReceivesDeveloperMenu() {
        Menu menu = factory.forUser(user(Role.DEVELOPER));

        assertInstanceOf(DeveloperMenu.class, menu);
        assertFalse(menu instanceof ReviewerMenu);
    }

    @Test
    void reviewerReceivesReviewerMenu() {
        Menu menu = factory.forUser(user(Role.REVIEWER));

        assertInstanceOf(ReviewerMenu.class, menu);
        assertInstanceOf(DeveloperMenu.class, menu);
    }

    @Test
    void adminReceivesAdminMenu() {
        Menu menu = factory.forUser(user(Role.ADMIN));

        assertInstanceOf(AdminMenu.class, menu);
        assertFalse(menu instanceof DeveloperMenu);
    }

    @Test
    void nullUserIsRejected() {
        ValidationException exception = assertThrows(ValidationException.class, () -> factory.forUser(null));

        assertEquals(MainMenuFactory.USER_REQUIRED, exception.getMessage());
    }

    @Test
    void developerMenuOmitsCategoryAndAdministrationOptions() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(SIGN_OUT_OPTION);
        MainMenuFactory menuFactory =
                new MainMenuFactory(
                        console,
                        authService(new SessionContext()),
                        authoringFlows(console),
                        reviewerFlows(console),
                        adminFlows(console),
                        changePasswordFlow(console));

        menuFactory.forUser(user(Role.DEVELOPER)).show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(DeveloperMenu.TITLE));
        assertTrue(printed.contains(DeveloperMenu.SEARCH_ARTICLES_LABEL));
        assertTrue(printed.contains(DeveloperMenu.CREATE_ARTICLE_LABEL));
        assertTrue(printed.contains(DeveloperMenu.OPEN_ARTICLE_LABEL));
        assertTrue(printed.contains(DeveloperMenu.MY_ARTICLES_LABEL));
        assertTrue(printed.contains(DeveloperMenu.FREQUENT_PROBLEMS_LABEL));
        assertFalse(printed.contains("Categories"));
        assertFalse(printed.contains("Manage categories"));
        assertFalse(printed.contains("View all users"));
        assertFalse(printed.contains("Change user role"));
        assertFalse(printed.contains("Activate or deactivate user"));
        assertFalse(printed.contains("View all articles"));
        assertFalse(printed.contains("Knowledge-base summary"));
        assertFalse(printed.contains("Review unverified"));
        assertFalse(printed.contains(ReviewerMenu.REVIEW_QUEUE_LABEL));
        assertFalse(printed.contains(ReviewerMenu.VERIFY_ARTICLE_LABEL));
    }

    @Test
    void reviewerMenuIncludesCreateArticle() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(REVIEWER_SIGN_OUT_OPTION);
        MainMenuFactory menuFactory =
                new MainMenuFactory(
                        console,
                        authService(new SessionContext()),
                        authoringFlows(console),
                        reviewerFlows(console),
                        adminFlows(console),
                        changePasswordFlow(console));

        menuFactory.forUser(user(Role.REVIEWER)).show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(ReviewerMenu.TITLE));
        assertTrue(printed.contains(DeveloperMenu.SEARCH_ARTICLES_LABEL));
        assertTrue(printed.contains(DeveloperMenu.CREATE_ARTICLE_LABEL));
        assertTrue(printed.contains(DeveloperMenu.OPEN_ARTICLE_LABEL));
        assertTrue(printed.contains(DeveloperMenu.MY_ARTICLES_LABEL));
        assertTrue(printed.contains(DeveloperMenu.FREQUENT_PROBLEMS_LABEL));
        assertTrue(printed.contains(ReviewerMenu.REVIEW_QUEUE_LABEL));
        assertTrue(printed.contains(ReviewerMenu.VERIFY_ARTICLE_LABEL));
        assertTrue(printed.contains(ReviewerMenu.CATEGORIES_LABEL));
        assertTrue(printed.contains(ReviewerMenu.SUMMARY_LABEL));
        assertFalse(printed.contains("Manage categories"));
        assertFalse(printed.contains("View all users"));
        assertFalse(printed.contains("Change user role"));
        assertFalse(printed.contains("Activate or deactivate user"));
        assertFalse(printed.contains("View all articles"));
    }

    @Test
    void developerMenuFromFactoryRunsCreateArticleForTheSignedInDeveloper() {
        ScriptedConsoleIO console = consoleForCreateThenSignOut();
        SessionContext session = signedInSession(user(Role.DEVELOPER));
        WiredArticles wired = ArticleCreationFixtures.wiredArticles();
        MainMenuFactory menuFactory =
                new MainMenuFactory(
                        console,
                        authService(session),
                        authoringFlows(console, wired),
                        reviewerFlows(console, wired),
                        adminFlows(console),
                        changePasswordFlow(console));

        menuFactory.forUser(user(Role.DEVELOPER)).show();

        Article saved = wired.articles.findById(1).orElseThrow();
        assertEquals(user(Role.DEVELOPER), saved.author());
        assertTrue(console.capturedOutput().contains(CreateArticleFlow.SAVED_PREFIX + saved.id()));
        assertFalse(session.isSignedIn());
    }

    @Test
    void reviewerMenuFromFactoryRunsCreateArticleForTheSignedInReviewer() {
        ScriptedConsoleIO console = consoleForCreateThenReviewerSignOut();
        SessionContext session = signedInSession(user(Role.REVIEWER));
        WiredArticles wired = ArticleCreationFixtures.wiredArticles();
        MainMenuFactory menuFactory =
                new MainMenuFactory(
                        console,
                        authService(session),
                        authoringFlows(console, wired),
                        reviewerFlows(console, wired),
                        adminFlows(console),
                        changePasswordFlow(console));

        menuFactory.forUser(user(Role.REVIEWER)).show();

        Article saved = wired.articles.findById(1).orElseThrow();
        assertEquals(user(Role.REVIEWER), saved.author());
        assertTrue(console.capturedOutput().contains(CreateArticleFlow.SAVED_PREFIX + saved.id()));
        assertFalse(session.isSignedIn());
    }

    @Test
    void adminMenuOmitsAuthoringOptions() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(ADMIN_SIGN_OUT_OPTION);
        MainMenuFactory menuFactory =
                new MainMenuFactory(
                        console,
                        authService(new SessionContext()),
                        authoringFlows(console),
                        reviewerFlows(console),
                        adminFlows(console),
                        changePasswordFlow(console));

        menuFactory.forUser(user(Role.ADMIN)).show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(AdminMenu.TITLE));
        assertTrue(printed.contains("1. View all users"));
        assertTrue(printed.contains("2. Change user role"));
        assertTrue(printed.contains("3. Activate or deactivate user"));
        assertTrue(printed.contains("4. Manage categories"));
        assertTrue(printed.contains("5. View all articles"));
        assertTrue(printed.contains("6. Knowledge-base summary"));
        assertTrue(printed.contains("7. Reset user password"));
        assertTrue(printed.contains("8. Change password"));
        assertTrue(printed.contains("9. Sign out"));
        assertFalse(printed.contains("Categories"));
        assertFalse(printed.contains("Search articles"));
        assertFalse(printed.contains("Create article"));
        assertFalse(printed.contains("Open article by id"));
        assertFalse(printed.contains("My articles"));
        assertFalse(printed.contains("Frequently encountered problems"));
        assertFalse(printed.contains("Edit"));
        assertFalse(printed.contains("Verify"));
        assertFalse(printed.contains("Rate"));
        assertFalse(printed.contains("encounter"));
        assertFalse(printed.contains(ReviewerMenu.REVIEW_QUEUE_LABEL));
        assertFalse(printed.contains(ReviewerMenu.VERIFY_ARTICLE_LABEL));
    }

    private static AuthService authService(SessionContext session) {
        return new AuthService(new InMemoryUserRepository(), new UnusedPasswordHasher(), session);
    }

    private static ChangePasswordFlow changePasswordFlow(ConsoleIO console) {
        return new ChangePasswordFlow(console, authService(new SessionContext()));
    }

    private static AuthoringFlows authoringFlows(ConsoleIO console) {
        return authoringFlows(console, ArticleCreationFixtures.wiredArticles());
    }

    private static AuthoringFlows authoringFlows(ConsoleIO console, WiredArticles wired) {
        return new AuthoringFlows(
                searchFlow(console),
                createArticleFlow(console, wired),
                openArticleFlow(console, wired),
                myArticlesFlow(console, wired),
                new FrequentProblemsFlow(
                        console,
                        wired.encounterService,
                        new CategoryService(new AccessPolicy(), wired.categories)));
    }

    private static SearchFlow searchFlow(ConsoleIO console) {
        WiredArticles wired = ArticleCreationFixtures.wiredArticles();
        return new SearchFlow(
                console,
                new SearchService(new AccessPolicy(), new EmptySearchRepository()),
                new CategoryService(new AccessPolicy(), new InMemoryCategoryRepository()),
                openArticleFlow(console, wired));
    }

    private static CreateArticleFlow createArticleFlow(ConsoleIO console) {
        return createArticleFlow(console, ArticleCreationFixtures.wiredArticles());
    }

    private static CreateArticleFlow createArticleFlow(ConsoleIO console, WiredArticles wired) {
        return new CreateArticleFlow(
                console, wired.service, new CategoryService(new AccessPolicy(), wired.categories));
    }

    private static OpenArticleFlow openArticleFlow(ConsoleIO console) {
        return openArticleFlow(console, ArticleCreationFixtures.wiredArticles());
    }

    private static OpenArticleFlow openArticleFlow(ConsoleIO console, WiredArticles wired) {
        return new OpenArticleFlow(
                console,
                wired.service,
                new ArticleView(),
                new EditArticleFlow(console, wired.service),
                new VersionHistoryFlow(console, wired.service),
                wired.ratingService,
                wired.encounterService);
    }

    private static MyArticlesFlow myArticlesFlow(ConsoleIO console) {
        return myArticlesFlow(console, ArticleCreationFixtures.wiredArticles());
    }

    private static MyArticlesFlow myArticlesFlow(ConsoleIO console, WiredArticles wired) {
        return new MyArticlesFlow(console, wired.service, openArticleFlow(console, wired));
    }

    private static ReviewQueueFlow reviewQueueFlow(ConsoleIO console) {
        return reviewQueueFlow(console, ArticleCreationFixtures.wiredArticles());
    }

    private static ReviewQueueFlow reviewQueueFlow(ConsoleIO console, WiredArticles wired) {
        return new ReviewQueueFlow(console, verificationService(wired), verifyArticleFlow(console, wired));
    }

    private static VerifyArticleFlow verifyArticleFlow(ConsoleIO console) {
        return verifyArticleFlow(console, ArticleCreationFixtures.wiredArticles());
    }

    private static VerifyArticleFlow verifyArticleFlow(ConsoleIO console, WiredArticles wired) {
        return new VerifyArticleFlow(console, wired.service, verificationService(wired), new ArticleView());
    }

    private static ReviewerFlows reviewerFlows(ConsoleIO console) {
        return reviewerFlows(console, ArticleCreationFixtures.wiredArticles());
    }

    private static ReviewerFlows reviewerFlows(ConsoleIO console, WiredArticles wired) {
        return new ReviewerFlows(
                reviewQueueFlow(console, wired),
                verifyArticleFlow(console, wired),
                new CategoriesFlow(console, new CategoryService(new AccessPolicy(), wired.categories)),
                summaryFlow(console));
    }

    private static AdminFlows adminFlows(ConsoleIO console) {
        UserAdminService userAdminService =
                new UserAdminService(new AccessPolicy(), new InMemoryUserRepository(), new UnusedPasswordHasher());
        CategoryService categoryService =
                new CategoryService(new AccessPolicy(), new InMemoryCategoryRepository());
        WiredArticles wired = ArticleCreationFixtures.wiredArticles();
        AuthService authService = authService(new SessionContext());
        return new AdminFlows(
                new UserListFlow(console, userAdminService),
                new ChangeRoleFlow(console, userAdminService),
                new ActivationFlow(console, userAdminService),
                new ManageCategoriesFlow(console, categoryService),
                new AllArticlesFlow(console, wired.service),
                summaryFlow(console),
                new ResetPasswordFlow(console, userAdminService, authService),
                new ChangePasswordFlow(console, authService));
    }

    private static SummaryFlow summaryFlow(ConsoleIO console) {
        return new SummaryFlow(
                console,
                new ReportService(new AccessPolicy(), new InMemoryReportRepository(new InMemoryStore())));
    }

    private static VerificationService verificationService(WiredArticles wired) {
        return new VerificationService(
                new AccessPolicy(), wired.articles, wired.verifications, wired.transactions);
    }

    private static ScriptedConsoleIO consoleForCreateThenSignOut() {
        List<String> inputs = new ArrayList<>();
        inputs.add("2");
        inputs.addAll(completeArticleInputs());
        inputs.add(SIGN_OUT_OPTION);
        return new ScriptedConsoleIO(inputs.toArray(String[]::new));
    }

    private static ScriptedConsoleIO consoleForCreateThenReviewerSignOut() {
        List<String> inputs = new ArrayList<>();
        inputs.add("2");
        inputs.addAll(completeArticleInputs());
        inputs.add(REVIEWER_SIGN_OUT_OPTION);
        return new ScriptedConsoleIO(inputs.toArray(String[]::new));
    }

    private static List<String> completeArticleInputs() {
        return List.of(
                "Nightly batch deadlock",
                "1",
                "Two updates wait on each other.",
                "PostgreSQL 16",
                "Lock order differs between jobs.",
                "Lock the parent row first.",
                "deadlock",
                "",
                "Lock tables in a fixed order",
                "Acquire locks from parent to child.",
                "n",
                "n");
    }

    private static SessionContext signedInSession(User user) {
        SessionContext session = new SessionContext();
        session.login(user);
        return session;
    }

    private static User user(Role role) {
        return new User(1, "Pat Example", "pat", "pat@devconnect.local", "stored-hash", role, true);
    }

    private static final class UnusedPasswordHasher implements PasswordHasher {

        @Override
        public String hash(char[] password) {
            return "hashed-password-value";
        }

        @Override
        public boolean matches(char[] password, String encodedHash) {
            return false;
        }
    }

    private static final class EmptySearchRepository implements SearchRepository {

        @Override
        public List<ArticleSummary> search(SearchCriteria criteria) {
            return List.of();
        }
    }
}
