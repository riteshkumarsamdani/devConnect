package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.Category;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.repository.memory.InMemoryCategoryRepository;
import com.devconnect.repository.memory.InMemoryUserRepository;
import com.devconnect.service.AccessPolicy;
import com.devconnect.service.ArticleCreationFixtures;
import com.devconnect.service.ArticleCreationFixtures.WiredArticles;
import com.devconnect.service.AuthService;
import com.devconnect.repository.memory.InMemoryReportRepository;
import com.devconnect.repository.memory.InMemoryStore;
import com.devconnect.service.CategoryService;
import com.devconnect.service.PasswordHasher;
import com.devconnect.service.ReportService;
import com.devconnect.service.SessionContext;
import com.devconnect.service.UserAdminService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AdminMenuTest {

    private static final String SENTINEL_HASH = "secret-hash-value";
    private static final String VIEW_ALL_USERS_OPTION = "1";
    private static final String CHANGE_ROLE_OPTION = "2";
    private static final String ACTIVATION_OPTION = "3";
    private static final String MANAGE_CATEGORIES_OPTION = "4";
    private static final String ALL_ARTICLES_OPTION = "5";
    private static final String SUMMARY_OPTION = "6";
    private static final String RESET_PASSWORD_OPTION = "7";
    private static final String CHANGE_PASSWORD_OPTION = "8";
    private static final String SIGN_OUT_OPTION = "9";
    private static final String RENAME_CATEGORY_OPTION = "3";
    private static final String MANAGE_CATEGORIES_BACK_OPTION = "4";

    private InMemoryUserRepository users;
    private InMemoryCategoryRepository categories;
    private User admin;
    private User rita;
    private User alice;
    private User bob;

    @BeforeEach
    void setUp() {
        users = new InMemoryUserRepository();
        categories = new InMemoryCategoryRepository();
        admin = saveUser("Ada Admin", "admin", "admin@devconnect.local", Role.ADMIN, true);
        rita = saveUser("Rita Reviewer", "rita", "rita@devconnect.local", Role.REVIEWER, true);
        alice = saveUser("Alice Dev", "alice", "alice@devconnect.local", Role.DEVELOPER, true);
        bob = saveUser("Bob Dev", "bob", "bob@devconnect.local", Role.DEVELOPER, false);
    }

    @Test
    void adminMenuDisplaysViewAllUsersAndSignOutOnly() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(SIGN_OUT_OPTION);
        SessionContext session = signedInSession();
        AdminMenu menu = adminMenu(console, session);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("1. View all users"));
        assertTrue(printed.contains("2. Change user role"));
        assertTrue(printed.contains("3. Activate or deactivate user"));
        assertTrue(printed.contains("4. Manage categories"));
        assertTrue(printed.contains("5. View all articles"));
        assertTrue(printed.contains("6. Knowledge-base summary"));
        assertTrue(printed.contains("7. Reset user password"));
        assertTrue(printed.contains("8. Change password"));
        assertTrue(printed.contains("9. Sign out"));
        assertFalse(printed.contains("Search articles"));
        assertFalse(printed.contains("Create article"));
        assertFalse(printed.contains("Open article by id"));
        assertFalse(printed.contains("Review unverified articles"));
        assertFalse(printed.contains("Verify article"));
        assertFalse(printed.contains("Delete"));
    }

    @Test
    void selectingViewAllUsersPrintsAllUsersWithoutHashesAndReturnsToAdminMenu() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(VIEW_ALL_USERS_OPTION, SIGN_OUT_OPTION);
        SessionContext session = signedInSession();
        AdminMenu menu = adminMenu(console, session);

        menu.show();

        String printed = console.capturedOutput();
        List<String> usersTable = TableFormatter.format(
                List.of("ID", "Full name", "Username", "Email", "Role", "Status"),
                List.of(
                        row(admin, "Active"),
                        row(rita, "Active"),
                        row(alice, "Active"),
                        row(bob, "Deactivated")));
        assertTrue(printed.contains(usersTable.get(1)));
        assertTrue(printed.contains(usersTable.get(2)));
        assertTrue(printed.contains(usersTable.get(3)));
        assertTrue(printed.contains(usersTable.get(4)));
        assertFalse(printed.contains(SENTINEL_HASH));
        assertEqualsAdminMenuShownTwice(printed);
        assertFalse(session.isSignedIn());
        assertTrue(session.getCurrentUser().isEmpty());
    }

    @Test
    void selectingChangeRoleUpdatesBobToReviewerAndReturnsToAdminMenu() {
        ScriptedConsoleIO console =
                new ScriptedConsoleIO(CHANGE_ROLE_OPTION, String.valueOf(bob.id()), "2", SIGN_OUT_OPTION);
        SessionContext session = signedInSession();
        AdminMenu menu = adminMenu(console, session);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Role updated: bob is now REVIEWER."));
        assertEquals(Role.REVIEWER, users.findById(bob.id()).orElseThrow().role());
        assertEqualsAdminMenuShownTwice(printed);
        assertFalse(session.isSignedIn());
        assertTrue(session.getCurrentUser().isEmpty());
    }

    @Test
    void selectingActivateOrDeactivateUpdatesBobAndReturnsToAdminMenu() {
        ScriptedConsoleIO console =
                new ScriptedConsoleIO(ACTIVATION_OPTION, String.valueOf(bob.id()), "y", SIGN_OUT_OPTION);
        SessionContext session = signedInSession();
        AdminMenu menu = adminMenu(console, session);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Account updated: bob is now Active."));
        assertTrue(users.findById(bob.id()).orElseThrow().active());
        assertEqualsAdminMenuShownTwice(printed);
        assertFalse(session.isSignedIn());
        assertTrue(session.getCurrentUser().isEmpty());
    }

    @Test
    void selectingManageCategoriesRenamesCategoryAndReturnsToMenu() {
        Category sql = categories.save(new Category(0, "SQL"));
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                MANAGE_CATEGORIES_OPTION,
                RENAME_CATEGORY_OPTION,
                "1",
                "Sql",
                MANAGE_CATEGORIES_BACK_OPTION,
                SIGN_OUT_OPTION);
        SessionContext session = signedInSession();
        AdminMenu menu = adminMenu(console, session);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Category renamed: Sql."));
        assertEquals("Sql", categories.findById(sql.id()).orElseThrow().name());
        assertEqualsAdminMenuShownTwice(printed);
        assertFalse(session.isSignedIn());
        assertTrue(session.getCurrentUser().isEmpty());
    }

    @Test
    void selectingViewAllArticlesPrintsArticlesAndReturnsToAdminMenu() {
        WiredArticles wired = ArticleCreationFixtures.wiredArticles();
        Article saved = wired.service.createArticle(
                alice, ArticleCreationFixtures.completeDraft(wired.sql.id()));
        ScriptedConsoleIO console = new ScriptedConsoleIO(ALL_ARTICLES_OPTION, SIGN_OUT_OPTION);
        SessionContext session = signedInSession();
        AdminMenu menu = adminMenu(console, session, wired);

        menu.show();

        String printed = console.capturedOutput();
        List<String> articlesTable = TableFormatter.format(
                List.of("ID", "Title", "Technology", "Status", "Author", "Version"),
                List.of(List.of(
                        String.valueOf(saved.id()),
                        saved.title(),
                        "SQL",
                        "UNVERIFIED",
                        alice.fullName(),
                        "v1")));
        assertTrue(printed.contains(AllArticlesFlow.HEADING));
        assertTrue(printed.contains(articlesTable.get(0)));
        assertTrue(printed.contains(articlesTable.get(1)));
        assertFalse(printed.contains(SENTINEL_HASH));
        assertEqualsAdminMenuShownTwice(printed);
        assertFalse(session.isSignedIn());
        assertTrue(session.getCurrentUser().isEmpty());
    }

    @Test
    void selectingSummaryPrintsKnowledgeBaseSummaryAndReturnsToMenu() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(SUMMARY_OPTION, SIGN_OUT_OPTION);
        SessionContext session = signedInSession();
        AdminMenu menu = adminMenu(console, session);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(SummaryFlow.HEADING));
        assertTrue(printed.contains("Total articles: 0"));
        assertTrue(printed.contains(SummaryFlow.NO_ENCOUNTERS_MESSAGE));
        assertEqualsAdminMenuShownTwice(printed);
        assertFalse(session.isSignedIn());
        assertTrue(session.getCurrentUser().isEmpty());
    }

    @Test
    void adminSignOutClearsTheSession() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(SIGN_OUT_OPTION);
        SessionContext session = signedInSession();
        AdminMenu menu = adminMenu(console, session);

        menu.show();

        assertFalse(session.isSignedIn());
        assertTrue(session.getCurrentUser().isEmpty());
    }

    private AdminMenu adminMenu(ScriptedConsoleIO console, SessionContext session) {
        return adminMenu(console, session, ArticleCreationFixtures.wiredArticles());
    }

    private AdminMenu adminMenu(ScriptedConsoleIO console, SessionContext session, WiredArticles wired) {
        AuthService authService = new AuthService(users, new UnusedPasswordHasher(), session);
        UserAdminService userAdminService = new UserAdminService(new AccessPolicy(), users, new UnusedPasswordHasher());
        CategoryService categoryService = new CategoryService(new AccessPolicy(), categories);
        AdminFlows adminFlows = new AdminFlows(
                new UserListFlow(console, userAdminService),
                new ChangeRoleFlow(console, userAdminService),
                new ActivationFlow(console, userAdminService),
                new ManageCategoriesFlow(console, categoryService),
                new AllArticlesFlow(console, wired.service),
                new SummaryFlow(
                        console,
                        new ReportService(
                                new AccessPolicy(), new InMemoryReportRepository(new InMemoryStore()))),
                new ResetPasswordFlow(console, userAdminService, authService),
                new ChangePasswordFlow(console, authService));
        return new AdminMenu(console, authService, admin, adminFlows);
    }

    private SessionContext signedInSession() {
        SessionContext session = new SessionContext();
        session.login(admin);
        return session;
    }

    private User saveUser(String fullName, String username, String email, Role role, boolean active) {
        User saved = users.save(new User(0, fullName, username, email, SENTINEL_HASH, role, true));
        if (!active) {
            users.updateActive(saved.id(), false);
            return saved.withActive(false);
        }
        return saved;
    }

    private static List<String> row(User user, String status) {
        return List.of(
                String.valueOf(user.id()),
                user.fullName(),
                user.username(),
                user.email(),
                String.valueOf(user.role()),
                status);
    }

    private static void assertEqualsAdminMenuShownTwice(String printed) {
        int first = printed.indexOf(AdminMenu.TITLE);
        int second = printed.indexOf(AdminMenu.TITLE, first + AdminMenu.TITLE.length());
        assertTrue(first >= 0);
        assertTrue(second > first);
    }

    private static final class UnusedPasswordHasher implements PasswordHasher {

        @Override
        public String hash(char[] password) {
            return SENTINEL_HASH;
        }

        @Override
        public boolean matches(char[] password, String encodedHash) {
            return false;
        }
    }
}
