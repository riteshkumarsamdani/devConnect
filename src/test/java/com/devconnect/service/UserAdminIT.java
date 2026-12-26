package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.dto.UserSummary;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.ValidationException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.DatabaseInitializer;
import com.devconnect.infra.JdbcTransactionManager;
import com.devconnect.repository.sqlite.SqliteArticleRepository;
import com.devconnect.repository.sqlite.SqliteUserRepository;
import com.devconnect.repository.sqlite.SqliteVerificationRepository;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UserAdminIT {

    private static final String SENTINEL_HASH = "secret-hash-value";

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private SqliteUserRepository users;
    private AccessPolicy accessPolicy;
    private UserAdminService userAdminService;
    private VerificationService verificationService;
    private User admin;
    private User rita;
    private User alice;
    private User bob;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("user-admin-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        users = new SqliteUserRepository(connectionProvider);
        accessPolicy = new AccessPolicy();
        userAdminService = new UserAdminService(accessPolicy, users);
        verificationService = new VerificationService(
                accessPolicy,
                new SqliteArticleRepository(connectionProvider),
                new SqliteVerificationRepository(connectionProvider),
                new JdbcTransactionManager(connectionProvider));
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
        userAdminService.changeRole(admin, bob.id(), Role.REVIEWER);

        User reloadedBob = users.findById(bob.id()).orElseThrow();

        assertEquals(Role.REVIEWER, reloadedBob.role());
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
    void soleActiveAdminCannotBeDemotedAgainstSqlite() {
        User deactivatedAdmin =
                users.save(unsavedUser("Dan Admin", "dan", "dan@devconnect.local", Role.ADMIN));
        users.updateActive(deactivatedAdmin.id(), false);
        deactivatedAdmin = deactivatedAdmin.withActive(false);

        User actor = deactivatedAdmin;
        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> userAdminService.changeRole(actor, admin.id(), Role.DEVELOPER));

        assertEquals("The last active administrator cannot be demoted", exception.getMessage());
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

    private static User unsavedUser(String fullName, String username, String email, Role role) {
        return new User(0, fullName, username, email, SENTINEL_HASH, role, true);
    }

    private static UserSummary summary(User user) {
        return new UserSummary(
                user.id(), user.fullName(), user.username(), user.email(), user.role(), user.active());
    }
}
