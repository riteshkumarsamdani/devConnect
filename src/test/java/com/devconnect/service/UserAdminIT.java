package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.dto.UserSummary;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.DatabaseInitializer;
import com.devconnect.repository.sqlite.SqliteUserRepository;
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
    private UserAdminService userAdminService;
    private User admin;
    private User rita;
    private User alice;
    private User bob;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("user-admin-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        users = new SqliteUserRepository(connectionProvider);
        userAdminService = new UserAdminService(new AccessPolicy(), users);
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

    private static User unsavedUser(String fullName, String username, String email, Role role) {
        return new User(0, fullName, username, email, SENTINEL_HASH, role, true);
    }

    private static UserSummary summary(User user) {
        return new UserSummary(
                user.id(), user.fullName(), user.username(), user.email(), user.role(), user.active());
    }
}
