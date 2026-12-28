package com.devconnect.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.DatabaseInitializer;
import com.devconnect.repository.sqlite.SqliteUserRepository;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SqliteUserRepositoryIT {

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private SqliteUserRepository users;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("user-repository-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        users = new SqliteUserRepository(connectionProvider);
    }

    @AfterEach
    void tearDown() {
        connectionProvider.close();
    }

    @Test
    void savePersistsEveryUserFieldAndAssignsAGeneratedId() throws SQLException {
        User saved = users.save(RepositoryFixtures.unsavedAlice());

        User loaded = users.findById(saved.id()).orElseThrow();

        assertEquals(1, saved.id());
        assertUserFields(saved, loaded);
        assertStoredUser(saved);
        assertFalse(connectionProvider.connection().isClosed());
    }

    @Test
    void findByUsernameIgnoresCase() {
        users.save(RepositoryFixtures.unsavedAlice());

        User found = users.findByUsername("alice").orElseThrow();

        assertEquals("Alice", found.username());
        assertEquals(Role.DEVELOPER, found.role());
        assertTrue(found.active());
    }

    @Test
    void existsByUsernameAndEmailIgnoreCase() {
        users.save(RepositoryFixtures.unsavedAlice());

        assertTrue(users.existsByUsername("ALICE"));
        assertTrue(users.existsByEmail("alice@devconnect.local"));
        assertFalse(users.existsByUsername("bob"));
        assertFalse(users.existsByEmail("bob@devconnect.local"));
    }

    @Test
    void saveMapsReviewerAdminAndInactiveFlags() throws SQLException {
        User reviewer = users.save(user("rita", "rita@devconnect.local", Role.REVIEWER, true));
        User admin = users.save(user("ada", "ada@devconnect.local", Role.ADMIN, false));

        assertEquals(Role.REVIEWER, users.findById(reviewer.id()).orElseThrow().role());
        assertEquals(Role.ADMIN, users.findById(admin.id()).orElseThrow().role());
        assertFalse(users.findById(admin.id()).orElseThrow().active());
        assertEquals(0, storedActiveFlag(admin.id()));
        assertEquals("ADMIN", storedRole(admin.id()));
    }

    @Test
    void displayReadsOmitThePasswordHash() {
        User saved = users.save(RepositoryFixtures.unsavedAlice());

        User listed = users.findAllForDisplay().getFirst();
        User loaded = users.findDisplayById(saved.id()).orElseThrow();

        assertEquals(saved.id(), listed.id());
        assertEquals(saved.username(), loaded.username());
        assertThrows(IllegalStateException.class, listed::passwordHash);
        assertThrows(IllegalStateException.class, loaded::passwordHash);
        assertEquals(saved.passwordHash(), users.findById(saved.id()).orElseThrow().passwordHash());
    }

    @Test
    void findAllReturnsEverySavedUserAsAnUnmodifiableList() {
        users.save(RepositoryFixtures.unsavedAlice());
        users.save(RepositoryFixtures.unsavedUser("bob", "bob@devconnect.local"));

        List<User> listed = users.findAll();

        assertEquals(2, listed.size());
        assertEquals("Alice", listed.getFirst().username());
        assertEquals("bob", listed.get(1).username());
        assertThrows(UnsupportedOperationException.class, () -> listed.add(RepositoryFixtures.unsavedAlice()));
    }

    @Test
    void updateRoleAndActiveChangeTheStoredRow() throws SQLException {
        User saved = users.save(RepositoryFixtures.unsavedAlice());

        users.updateRole(saved.id(), Role.REVIEWER);
        users.updateActive(saved.id(), false);
        User updated = users.findById(saved.id()).orElseThrow();

        assertEquals(Role.REVIEWER, updated.role());
        assertFalse(updated.active());
        assertEquals("REVIEWER", storedRole(saved.id()));
        assertEquals(0, storedActiveFlag(saved.id()));
    }

    @Test
    void updateRoleSucceedsWhenTheRequestedRoleIsAlreadyStored() throws SQLException {
        User saved = users.save(RepositoryFixtures.unsavedAlice());

        users.updateRole(saved.id(), Role.DEVELOPER);
        User unchanged = users.findById(saved.id()).orElseThrow();

        assertEquals(Role.DEVELOPER, unchanged.role());
        assertEquals("DEVELOPER", storedRole(saved.id()));
    }

    @Test
    void countActiveAdminsCountsOnlyActiveAdminRows() {
        users.save(user("ada", "ada@devconnect.local", Role.ADMIN, true));
        users.save(user("dan", "dan@devconnect.local", Role.ADMIN, false));
        users.save(user("rita", "rita@devconnect.local", Role.REVIEWER, true));
        users.save(user("alice", "alice@devconnect.local", Role.DEVELOPER, true));

        int activeAdmins = users.countActiveAdmins();

        assertEquals(1, activeAdmins);
    }

    @Test
    void updateActiveSucceedsWhenTheRequestedFlagIsAlreadyStored() throws SQLException {
        User saved = users.save(RepositoryFixtures.unsavedAlice());

        users.updateActive(saved.id(), true);
        User unchanged = users.findById(saved.id()).orElseThrow();

        assertTrue(unchanged.active());
        assertEquals(1, storedActiveFlag(saved.id()));
    }

    @Test
    void missingUsersReturnEmptyResultsAndRejectedUpdates() {
        assertTrue(users.findById(42).isEmpty());
        assertTrue(users.findByUsername("missing").isEmpty());
        assertThrows(NotFoundException.class, () -> users.updateRole(42, Role.REVIEWER));
        assertThrows(NotFoundException.class, () -> users.updateActive(42, false));
        assertThrows(NotFoundException.class, () -> users.updatePasswordHash(42, "replacement-hash"));
    }

    @Test
    void updatePasswordHashPersistsAcrossReopenWithoutChangingOtherFields() throws SQLException {
        User saved = users.save(RepositoryFixtures.unsavedAlice());
        String originalEmail = saved.email();
        Role originalRole = saved.role();
        boolean originalActive = saved.active();

        users.updatePasswordHash(saved.id(), "replacement-hash-value");
        connectionProvider.close();

        connectionProvider = new ConnectionProvider(tempDirectory.resolve("user-repository-it.db"));
        users = new SqliteUserRepository(connectionProvider);
        User reloaded = users.findById(saved.id()).orElseThrow();

        assertEquals("replacement-hash-value", reloaded.passwordHash());
        assertEquals(originalRole, reloaded.role());
        assertEquals(originalActive, reloaded.active());
        assertEquals(originalEmail, reloaded.email());
        assertEquals(saved.username(), reloaded.username());
        assertEquals(saved.fullName(), reloaded.fullName());
        assertStoredUser(reloaded);
    }

    @Test
    void duplicateUsernameAndEmailAreRejectedWithoutAddingARow() throws SQLException {
        users.save(RepositoryFixtures.unsavedAlice());

        DataAccessException duplicateUsername = assertThrows(
                DataAccessException.class,
                () -> users.save(RepositoryFixtures.unsavedUser("alice", "other@devconnect.local")));
        DataAccessException duplicateEmail = assertThrows(
                DataAccessException.class,
                () -> users.save(RepositoryFixtures.unsavedUser("bob", "ALICE@DEVCONNECT.LOCAL")));

        assertSafeFailure(duplicateUsername);
        assertSafeFailure(duplicateEmail);
        assertEquals(1, userCount());
    }

    @Test
    void databaseErrorsAreWrappedWithoutExposingSql() throws SQLException {
        dropUsersTable();

        DataAccessException exception = assertThrows(DataAccessException.class, users::findAll);

        assertSafeFailure(exception);
        assertEquals("Users could not be loaded.", exception.getMessage());
    }

    private void assertUserFields(User expected, User actual) {
        assertEquals(expected.id(), actual.id());
        assertEquals(expected.fullName(), actual.fullName());
        assertEquals(expected.username(), actual.username());
        assertEquals(expected.email(), actual.email());
        assertEquals(expected.passwordHash(), actual.passwordHash());
        assertEquals(expected.role(), actual.role());
        assertEquals(expected.active(), actual.active());
    }

    private void assertStoredUser(User expected) throws SQLException {
        String sql = """
                SELECT full_name, username, email, password_hash, role, is_active
                FROM users WHERE id = ?
                """;
        try (PreparedStatement statement = connectionProvider.connection().prepareStatement(sql)) {
            statement.setInt(1, expected.id());
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                assertEquals(expected.fullName(), resultSet.getString("full_name"));
                assertEquals(expected.username(), resultSet.getString("username"));
                assertEquals(expected.email(), resultSet.getString("email"));
                assertEquals(expected.passwordHash(), resultSet.getString("password_hash"));
                assertEquals(expected.role().name(), resultSet.getString("role"));
                assertEquals(1, resultSet.getInt("is_active"));
            }
        }
    }

    private void assertSafeFailure(DataAccessException exception) {
        String message = exception.getMessage().toLowerCase();
        assertFalse(message.contains("select"));
        assertFalse(message.contains("insert"));
        assertFalse(message.contains("update"));
        assertFalse(message.contains("sqlite"));
        assertInstanceOf(SQLException.class, exception.getCause());
    }

    private int storedActiveFlag(int userId) throws SQLException {
        return storedInt(userId, "SELECT is_active FROM users WHERE id = ?");
    }

    private String storedRole(int userId) throws SQLException {
        try (PreparedStatement statement =
                connectionProvider.connection().prepareStatement("SELECT role FROM users WHERE id = ?")) {
            statement.setInt(1, userId);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getString(1);
            }
        }
    }

    private int storedInt(int userId, String sql) throws SQLException {
        try (PreparedStatement statement = connectionProvider.connection().prepareStatement(sql)) {
            statement.setInt(1, userId);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getInt(1);
            }
        }
    }

    private int userCount() throws SQLException {
        try (Statement statement = connectionProvider.connection().createStatement();
                ResultSet resultSet = statement.executeQuery("SELECT COUNT(*) FROM users")) {
            assertTrue(resultSet.next());
            return resultSet.getInt(1);
        }
    }

    private void dropUsersTable() throws SQLException {
        try (Statement statement = connectionProvider.connection().createStatement()) {
            statement.execute("DROP TABLE users");
        }
    }

    private static User user(String username, String email, Role role, boolean active) {
        return new User(0, username + " Example", username, email, "stored-hash-" + username, role, active);
    }
}
