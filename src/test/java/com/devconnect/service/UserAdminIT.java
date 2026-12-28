package com.devconnect.service;

import java.time.Clock;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.Category;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.dto.UserSummary;
import com.devconnect.exception.AuthenticationException;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.ValidationException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.DatabaseInitializer;
import com.devconnect.infra.JdbcTransactionManager;
import com.devconnect.repository.sqlite.SqliteArticleRepository;
import com.devconnect.repository.sqlite.SqliteArticleVersionRepository;
import com.devconnect.repository.sqlite.SqliteCategoryRepository;
import com.devconnect.repository.sqlite.SqliteContributorRepository;
import com.devconnect.repository.sqlite.SqliteTagRepository;
import com.devconnect.repository.sqlite.SqliteUserRepository;
import com.devconnect.repository.sqlite.SqliteEncounterRepository;
import com.devconnect.repository.sqlite.SqliteRatingRepository;
import com.devconnect.repository.sqlite.SqliteVerificationRepository;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UserAdminIT {

    private static final String SENTINEL_HASH = "secret-hash-value";
    private static final String LOGIN_PASSWORD = "correct-horse";

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private SqliteUserRepository users;
    private AccessPolicy accessPolicy;
    private UserAdminService userAdminService;
    private VerificationService verificationService;
    private ArticleService articleService;
    private AuthService authService;
    private SessionContext session;
    private Pbkdf2PasswordHasher passwordHasher;
    private Category sql;
    private User admin;
    private User rita;
    private User alice;
    private User bob;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("user-admin-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        users = new SqliteUserRepository(connectionProvider);
        SqliteCategoryRepository categories = new SqliteCategoryRepository(connectionProvider);
        SqliteTagRepository tags = new SqliteTagRepository(connectionProvider);
        SqliteArticleRepository articles = new SqliteArticleRepository(connectionProvider);
        SqliteArticleVersionRepository articleVersions = new SqliteArticleVersionRepository(connectionProvider);
        SqliteVerificationRepository verifications = new SqliteVerificationRepository(connectionProvider);
        JdbcTransactionManager transactionManager = new JdbcTransactionManager(connectionProvider);
        accessPolicy = new AccessPolicy();
        passwordHasher = new Pbkdf2PasswordHasher();
        userAdminService = new UserAdminService(accessPolicy, users, passwordHasher);
        verificationService = new VerificationService(
                accessPolicy, articles, verifications, transactionManager, Clock.systemUTC());
        articleService = new ArticleService(
                accessPolicy,
                new ArticleValidator(categories),
                articles,
                tags,
                categories,
                articleVersions,
                verifications,
                new SqliteRatingRepository(connectionProvider),
                new SqliteEncounterRepository(connectionProvider),
                transactionManager,
                new ArticleRevisionWriter(
                        articles,
                        articleVersions,
                        new SqliteContributorRepository(connectionProvider, Clock.systemUTC()),
                        transactionManager, Clock.systemUTC()), Clock.systemUTC());
        session = new SessionContext();
        authService = new AuthService(users, passwordHasher, session);
        sql = categories.findByName("SQL").orElseThrow();
        admin = users.save(unsavedUser("Ada Admin", "admin", "admin@devconnect.local", Role.ADMIN));
        rita = users.save(unsavedUser("Rita Reviewer", "rita", "rita@devconnect.local", Role.REVIEWER));
        alice = users.save(unsavedUser("Alice Dev", "alice", "alice@devconnect.local", Role.DEVELOPER));
        bob = users.save(unsavedUser("Bob Dev", "bob", "bob@devconnect.local", Role.DEVELOPER));
        users.updateActive(bob.id(), false);
        bob = bob.withActive(false);
    }

    @AfterEach
    void tearDown() {
        connectionProvider.close();
    }

    @Test
    void adminListsAllFourStoredUsersInIdOrderWithActiveAndDeactivatedStatus() {
        List<UserSummary> listed = userAdminService.listUsers(admin);

        assertEquals(4, listed.size());
        assertEquals(summary(admin), listed.get(0));
        assertEquals(summary(rita), listed.get(1));
        assertEquals(summary(alice), listed.get(2));
        assertEquals(summary(bob), listed.get(3));
    }

    @Test
    void developerCannotListUsersAgainstSqlite() {
        AuthorizationException exception =
                assertThrows(AuthorizationException.class, () -> userAdminService.listUsers(alice));

        assertEquals("Admin permission is required.", exception.getMessage());
    }

    @Test
    void reviewerCannotListUsersAgainstSqlite() {
        AuthorizationException exception =
                assertThrows(AuthorizationException.class, () -> userAdminService.listUsers(rita));

        assertEquals("Admin permission is required.", exception.getMessage());
    }

    @Test
    void promotedDeveloperCanSignInAndGetsReviewerPermissions() {
        users.updateActive(bob.id(), true);
        userAdminService.changeRole(admin, bob.id(), Role.REVIEWER);

        User reloadedBob = users.findById(bob.id()).orElseThrow();

        assertEquals(Role.REVIEWER, reloadedBob.role());
        assertTrue(reloadedBob.active());
        assertDoesNotThrow(() -> accessPolicy.requireReviewer(reloadedBob));
    }

    @Test
    void demotedReviewerCannotLoadReviewQueue() {
        userAdminService.changeRole(admin, rita.id(), Role.DEVELOPER);
        User reloadedRita = users.findById(rita.id()).orElseThrow();

        AuthorizationException exception = assertThrows(
                AuthorizationException.class, () -> verificationService.getUnverifiedQueue(reloadedRita));

        assertEquals("Reviewer permission is required.", exception.getMessage());
        assertEquals(Role.DEVELOPER, reloadedRita.role());
    }

    @Test
    void adminCannotChangeOwnRoleAgainstSqlite() {
        ValidationException exception = assertThrows(
                ValidationException.class, () -> userAdminService.changeRole(admin, admin.id(), Role.REVIEWER));

        assertEquals("You cannot change your own role", exception.getMessage());
        assertEquals(Role.ADMIN, users.findById(admin.id()).orElseThrow().role());
    }

    @Test
    void deactivatedAdminCannotDemoteTheLastActiveAdminAgainstSqlite() {
        User deactivatedAdmin =
                users.save(unsavedUser("Dan Admin", "dan", "dan@devconnect.local", Role.ADMIN));
        users.updateActive(deactivatedAdmin.id(), false);
        deactivatedAdmin = deactivatedAdmin.withActive(false);

        User actor = deactivatedAdmin;
        AuthorizationException exception = assertThrows(
                AuthorizationException.class,
                () -> userAdminService.changeRole(actor, admin.id(), Role.DEVELOPER));

        assertEquals("This account is deactivated.", exception.getMessage());
        assertEquals(Role.ADMIN, users.findById(admin.id()).orElseThrow().role());
    }

    @Test
    void secondActiveAdminCanBeDemotedAgainstSqlite() {
        User secondAdmin = users.save(unsavedUser("Bea Admin", "bea", "bea@devconnect.local", Role.ADMIN));

        UserSummary updated = userAdminService.changeRole(admin, secondAdmin.id(), Role.DEVELOPER);

        assertEquals(Role.DEVELOPER, updated.role());
        assertEquals(Role.DEVELOPER, users.findById(secondAdmin.id()).orElseThrow().role());
        assertEquals(1, users.countActiveAdmins());
    }

    @Test
    void deactivatedDeveloperCannotSignInAndArticlesStayVisibleWithAuthorName() {
        char[] passwordChars = LOGIN_PASSWORD.toCharArray();
        try {
            User loginBob = saveLoginUser(
                    "Bob Login", "loginbob", "loginbob@devconnect.local", Role.DEVELOPER, true, passwordChars);
            Article article = articleService.createArticle(
                    loginBob, ArticleCreationFixtures.completeDraft(sql.id()));

            userAdminService.setActive(admin, loginBob.id(), false);
            AuthenticationException exception = assertThrows(
                    AuthenticationException.class,
                    () -> authService.login(loginBob.username(), passwordChars));

            assertEquals("This account is deactivated. Contact an administrator.", exception.getMessage());
            assertFalse(session.isSignedIn());
            assertEquals(
                    loginBob.fullName(),
                    articleService.getArticleDetails(alice, article.id()).authorName());
        } finally {
            Arrays.fill(passwordChars, '\0');
        }
    }

    @Test
    void reactivatedDeveloperCanSignInAgainAgainstSqlite() {
        char[] passwordChars = LOGIN_PASSWORD.toCharArray();
        try {
            User loginUser = saveLoginUser(
                    "Cara Dev", "cara", "cara@devconnect.local", Role.DEVELOPER, false, passwordChars);

            userAdminService.setActive(admin, loginUser.id(), true);
            User signedIn = authService.login(loginUser.username(), passwordChars);

            assertEquals(loginUser.id(), signedIn.id());
            assertTrue(session.isSignedIn());
            assertEquals(loginUser.id(), session.getCurrentUser().orElseThrow().id());
        } finally {
            Arrays.fill(passwordChars, '\0');
        }
    }

    @Test
    void adminCannotDeactivateOwnAccountAgainstSqlite() {
        ValidationException exception = assertThrows(
                ValidationException.class, () -> userAdminService.setActive(admin, admin.id(), false));

        assertEquals("You cannot deactivate your own account", exception.getMessage());
        assertTrue(users.findById(admin.id()).orElseThrow().active());
    }

    @Test
    void deactivatedAdminCannotDeactivateTheLastActiveAdminAgainstSqlite() {
        User deactivatedAdmin =
                users.save(unsavedUser("Dan Admin", "dan", "dan@devconnect.local", Role.ADMIN));
        users.updateActive(deactivatedAdmin.id(), false);
        deactivatedAdmin = deactivatedAdmin.withActive(false);

        User actor = deactivatedAdmin;
        AuthorizationException exception = assertThrows(
                AuthorizationException.class, () -> userAdminService.setActive(actor, admin.id(), false));

        assertEquals("This account is deactivated.", exception.getMessage());
        assertTrue(users.findById(admin.id()).orElseThrow().active());
    }

    @Test
    void secondActiveAdminCanBeDeactivatedAndCannotSignInAgainstSqlite() {
        char[] passwordChars = LOGIN_PASSWORD.toCharArray();
        try {
            User secondAdmin = saveLoginUser(
                    "Bea Admin", "bea", "bea@devconnect.local", Role.ADMIN, true, passwordChars);

            UserSummary updated = userAdminService.setActive(admin, secondAdmin.id(), false);

            assertFalse(updated.active());
            assertEquals(1, users.countActiveAdmins());
            AuthenticationException exception = assertThrows(
                    AuthenticationException.class,
                    () -> authService.login(secondAdmin.username(), passwordChars));
            assertEquals("This account is deactivated. Contact an administrator.", exception.getMessage());
            assertFalse(session.isSignedIn());
        } finally {
            Arrays.fill(passwordChars, '\0');
        }
    }

    private User saveLoginUser(
            String fullName, String username, String email, Role role, boolean active, char[] passwordChars) {
        String passwordHash = passwordHasher.hash(passwordChars);
        User saved = users.save(new User(0, fullName, username, email, passwordHash, role, true));
        if (!active) {
            users.updateActive(saved.id(), false);
            return saved.withActive(false);
        }
        return saved;
    }

    private static User unsavedUser(String fullName, String username, String email, Role role) {
        return new User(0, fullName, username, email, SENTINEL_HASH, role, true);
    }

    private static UserSummary summary(User user) {
        return new UserSummary(
                user.id(), user.fullName(), user.username(), user.email(), user.role(), user.active());
    }
}
