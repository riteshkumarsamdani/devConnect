package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.dto.SearchCriteria;
import com.devconnect.repository.SearchRepository;
import com.devconnect.repository.memory.InMemoryCategoryRepository;
import com.devconnect.repository.memory.InMemoryUserRepository;
import com.devconnect.service.AccessPolicy;
import com.devconnect.service.ArticleCreationFixtures;
import com.devconnect.service.AuthService;
import com.devconnect.repository.memory.InMemoryReportRepository;
import com.devconnect.repository.memory.InMemoryStore;
import com.devconnect.service.CategoryService;
import com.devconnect.service.ReportService;
import com.devconnect.service.SearchService;
import com.devconnect.service.PasswordHasher;
import com.devconnect.service.SessionContext;
import com.devconnect.service.UserAdminService;
import com.devconnect.service.VerificationService;
import java.util.List;
import org.junit.jupiter.api.Test;

class RoleMenuTest {

    private static final String DEVELOPER_SIGN_OUT_OPTION = "7";
    private static final String REVIEWER_SIGN_OUT_OPTION = "11";
    private static final String ADMIN_SIGN_OUT_OPTION = "9";

    @Test
    void developerMenuShowsDeveloperOperationsOnly() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(DEVELOPER_SIGN_OUT_OPTION);
        SessionContext session = signedInSession(Role.DEVELOPER);
        AuthService authService = authService(session);
        DeveloperMenu menu = new DeveloperMenu(
                console,
                authService,
                signedInUser(Role.DEVELOPER),
                authoringFlows(console),
                new ChangePasswordFlow(console, authService));

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(DeveloperMenu.TITLE));
        assertTrue(printed.contains("1. " + DeveloperMenu.SEARCH_ARTICLES_LABEL));
        assertTrue(printed.contains("2. " + DeveloperMenu.CREATE_ARTICLE_LABEL));
        assertTrue(printed.contains("3. " + DeveloperMenu.OPEN_ARTICLE_LABEL));
        assertTrue(printed.contains("4. " + DeveloperMenu.MY_ARTICLES_LABEL));
        assertTrue(printed.contains("5. " + DeveloperMenu.FREQUENT_PROBLEMS_LABEL));
        assertTrue(printed.contains("6. " + DeveloperMenu.CHANGE_PASSWORD_LABEL));
        assertTrue(printed.contains("7. " + DeveloperMenu.SIGN_OUT_LABEL));
        assertFalse(printed.contains("Review unverified"));
        assertFalse(printed.contains(ReviewerMenu.VERIFY_ARTICLE_LABEL));
        assertFalse(printed.contains("Categories"));
        assertFalse(printed.contains("View all users"));
        assertFalse(printed.contains("Change user role"));
        assertFalse(printed.contains("Activate or deactivate user"));
        assertFalse(printed.contains("Manage categories"));
        assertFalse(printed.contains("View all articles"));
        assertFalse(printed.contains("Knowledge-base summary"));
        assertFalse(printed.contains("Delete"));
        assertFalse(printed.contains(AdminMenu.TITLE));
        assertFalse(session.isSignedIn());
    }

    @Test
    void reviewerMenuIncludesDeveloperAndReviewerOperations() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(REVIEWER_SIGN_OUT_OPTION);
        SessionContext session = signedInSession(Role.REVIEWER);
        AuthService authService = authService(session);
        ReviewerMenu menu = new ReviewerMenu(
                console,
                authService,
                signedInUser(Role.REVIEWER),
                authoringFlows(console),
                reviewerFlows(console),
                new ChangePasswordFlow(console, authService));

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(ReviewerMenu.TITLE));
        assertTrue(printed.contains("1. " + DeveloperMenu.SEARCH_ARTICLES_LABEL));
        assertTrue(printed.contains("2. " + DeveloperMenu.CREATE_ARTICLE_LABEL));
        assertTrue(printed.contains("3. " + DeveloperMenu.OPEN_ARTICLE_LABEL));
        assertTrue(printed.contains("4. " + DeveloperMenu.MY_ARTICLES_LABEL));
        assertTrue(printed.contains("5. " + DeveloperMenu.FREQUENT_PROBLEMS_LABEL));
        assertTrue(printed.contains("6. " + ReviewerMenu.REVIEW_QUEUE_LABEL));
        assertTrue(printed.contains("7. " + ReviewerMenu.VERIFY_ARTICLE_LABEL));
        assertTrue(printed.contains("8. " + ReviewerMenu.CATEGORIES_LABEL));
        assertTrue(printed.contains("9. " + ReviewerMenu.SUMMARY_LABEL));
        assertTrue(printed.contains("10. " + DeveloperMenu.CHANGE_PASSWORD_LABEL));
        assertTrue(printed.contains("11. " + DeveloperMenu.SIGN_OUT_LABEL));
        assertFalse(printed.contains("View all users"));
        assertFalse(printed.contains("Change user role"));
        assertFalse(printed.contains("Activate or deactivate user"));
        assertFalse(printed.contains("Manage categories"));
        assertFalse(printed.contains("View all articles"));
        assertFalse(printed.contains(AdminMenu.TITLE));
        assertFalse(session.isSignedIn());
    }

    @Test
    void adminMenuContainsAdministrationOperationsOnly() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(ADMIN_SIGN_OUT_OPTION);
        SessionContext session = signedInSession(Role.ADMIN);
        AdminMenu menu = new AdminMenu(
                console, authService(session), signedInUser(Role.ADMIN), adminFlows(console));

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(AdminMenu.TITLE));
        assertTrue(printed.contains("1. " + AdminMenu.VIEW_ALL_USERS_LABEL));
        assertTrue(printed.contains("2. " + AdminMenu.CHANGE_ROLE_LABEL));
        assertTrue(printed.contains("3. " + AdminMenu.ACTIVATION_LABEL));
        assertTrue(printed.contains("4. " + AdminMenu.MANAGE_CATEGORIES_LABEL));
        assertTrue(printed.contains("5. " + AdminMenu.ALL_ARTICLES_LABEL));
        assertTrue(printed.contains("6. " + AdminMenu.SUMMARY_LABEL));
        assertTrue(printed.contains("7. " + AdminMenu.RESET_PASSWORD_LABEL));
        assertTrue(printed.contains("8. " + AdminMenu.CHANGE_PASSWORD_LABEL));
        assertTrue(printed.contains("9. " + AdminMenu.SIGN_OUT_LABEL));
        assertFalse(printed.contains("Delete"));
        assertFalse(printed.contains(DeveloperMenu.TITLE));
        assertFalse(printed.contains("Search articles"));
        assertFalse(printed.contains("Create article"));
        assertFalse(printed.contains("Open article by id"));
        assertFalse(printed.contains("My articles"));
        assertFalse(printed.contains("Frequently encountered problems"));
        assertFalse(printed.contains("Edit article"));
        assertFalse(printed.contains("Verify"));
        assertFalse(printed.contains(ReviewerMenu.VERIFY_ARTICLE_LABEL));
        assertFalse(printed.contains("Rate"));
        assertFalse(printed.contains("encounter"));
        assertFalse(printed.contains("Review unverified"));
        assertFalse(session.isSignedIn());
    }

    @Test
    void developerSignOutClearsTheSession() {
        assertSignOutClearsSession(Role.DEVELOPER);
    }

    @Test
    void reviewerSignOutClearsTheSession() {
        assertSignOutClearsSession(Role.REVIEWER);
    }

    @Test
    void adminSignOutClearsTheSession() {
        assertSignOutClearsSession(Role.ADMIN);
    }

    private static void assertSignOutClearsSession(Role role) {
        String signOutOption = signOutOption(role);
        ScriptedConsoleIO console = new ScriptedConsoleIO(signOutOption);
        SessionContext session = signedInSession(role);
        menuFor(console, session, role).show();

        assertFalse(session.isSignedIn());
        assertTrue(session.getCurrentUser().isEmpty());
    }

    private static Menu menuFor(ScriptedConsoleIO console, SessionContext session, Role role) {
        AuthService authService = authService(session);
        User user = signedInUser(role);
        return switch (role) {
            case DEVELOPER -> new DeveloperMenu(
                    console, authService, user, authoringFlows(console), new ChangePasswordFlow(console, authService));
            case REVIEWER -> new ReviewerMenu(
                    console,
                    authService,
                    user,
                    authoringFlows(console),
                    reviewerFlows(console),
                    new ChangePasswordFlow(console, authService));
            case ADMIN -> new AdminMenu(console, authService, user, adminFlows(console));
        };
    }

    private static SessionContext signedInSession(Role role) {
        SessionContext session = new SessionContext();
        session.login(signedInUser(role));
        return session;
    }

    private static AuthService authService(SessionContext session) {
        return new AuthService(new InMemoryUserRepository(), new UnusedPasswordHasher(), session);
    }

    private static AuthoringFlows authoringFlows(ConsoleIO console) {
        return new AuthoringFlows(
                searchFlow(console),
                createArticleFlow(console),
                openArticleFlow(console),
                myArticlesFlow(console),
                frequentProblemsFlow(console));
    }

    private static FrequentProblemsFlow frequentProblemsFlow(ConsoleIO console) {
        ArticleCreationFixtures.WiredArticles wired = ArticleCreationFixtures.wiredArticles();
        return new FrequentProblemsFlow(
                console, wired.encounterService, new CategoryService(new AccessPolicy(), wired.categories));
    }

    private static SearchFlow searchFlow(ConsoleIO console) {
        return new SearchFlow(
                console,
                new SearchService(new AccessPolicy(), new EmptySearchRepository()),
                new CategoryService(new AccessPolicy(), new InMemoryCategoryRepository()),
                openArticleFlow(console));
    }

    private static CreateArticleFlow createArticleFlow(ConsoleIO console) {
        ArticleCreationFixtures.WiredArticles wired = ArticleCreationFixtures.wiredArticles();
        return new CreateArticleFlow(
                console, wired.service, new CategoryService(new AccessPolicy(), wired.categories));
    }

    private static ReviewQueueFlow reviewQueueFlow(ConsoleIO console) {
        ArticleCreationFixtures.WiredArticles wired = ArticleCreationFixtures.wiredArticles();
        return new ReviewQueueFlow(console, verificationService(wired), verifyArticleFlow(console));
    }

    private static VerifyArticleFlow verifyArticleFlow(ConsoleIO console) {
        ArticleCreationFixtures.WiredArticles wired = ArticleCreationFixtures.wiredArticles();
        return new VerifyArticleFlow(console, wired.service, verificationService(wired), new ArticleView());
    }

    private static ReviewerFlows reviewerFlows(ConsoleIO console) {
        ArticleCreationFixtures.WiredArticles wired = ArticleCreationFixtures.wiredArticles();
        return new ReviewerFlows(
                reviewQueueFlow(console),
                verifyArticleFlow(console),
                new CategoriesFlow(console, new CategoryService(new AccessPolicy(), wired.categories)),
                summaryFlow(console));
    }

    private static AdminFlows adminFlows(ConsoleIO console) {
        UserAdminService userAdminService =
                new UserAdminService(new AccessPolicy(), new InMemoryUserRepository(), new UnusedPasswordHasher());
        CategoryService categoryService =
                new CategoryService(new AccessPolicy(), new InMemoryCategoryRepository());
        ArticleCreationFixtures.WiredArticles wired = ArticleCreationFixtures.wiredArticles();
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

    private static VerificationService verificationService(ArticleCreationFixtures.WiredArticles wired) {
        return new VerificationService(
                new AccessPolicy(), wired.articles, wired.verifications, wired.transactions);
    }

    private static String signOutOption(Role role) {
        return switch (role) {
            case ADMIN -> ADMIN_SIGN_OUT_OPTION;
            case REVIEWER -> REVIEWER_SIGN_OUT_OPTION;
            case DEVELOPER -> DEVELOPER_SIGN_OUT_OPTION;
        };
    }

    private static MyArticlesFlow myArticlesFlow(ConsoleIO console) {
        ArticleCreationFixtures.WiredArticles wired = ArticleCreationFixtures.wiredArticles();
        return new MyArticlesFlow(console, wired.service, openArticleFlow(console));
    }

    private static OpenArticleFlow openArticleFlow(ConsoleIO console) {
        ArticleCreationFixtures.WiredArticles wired = ArticleCreationFixtures.wiredArticles();
        return new OpenArticleFlow(
                console,
                wired.service,
                new ArticleView(),
                new EditArticleFlow(console, wired.service),
                new VersionHistoryFlow(console, wired.service),
                wired.ratingService,
                wired.encounterService);
    }

    private static User signedInUser(Role role) {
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
