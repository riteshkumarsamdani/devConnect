package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.DuplicateException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.DatabaseInitializer;
import com.devconnect.infra.JdbcTransactionManager;
import com.devconnect.repository.sqlite.SqliteUserRepository;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DemoDataIT {

    private static final String ALREADY_LOADED = "Demo data is already loaded";
    private static final Map<String, String> DEMO_PASSWORDS = demoPasswords();

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private SqliteUserRepository users;
    private DemoDataService demoDataService;
    private AuthService authService;
    private SessionContext session;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("demo-data-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        users = new SqliteUserRepository(connectionProvider);
        JdbcTransactionManager transactionManager = new JdbcTransactionManager(connectionProvider);
        PasswordHasher passwordHasher = new Pbkdf2PasswordHasher();
        demoDataService = new DemoDataService(users, passwordHasher, transactionManager);
        session = new SessionContext();
        authService = new AuthService(users, passwordHasher, session);
    }

    @AfterEach
    void tearDown() {
        connectionProvider.close();
    }

    @Test
    void loadPersistsFourDemoUsersWithPbkdf2HashesAndAllCanSignIn() throws SQLException {
        demoDataService.load();

        assertEquals(4, userCount());
        assertStoredDemoUser("admin", Role.ADMIN);
        assertStoredDemoUser("rita", Role.REVIEWER);
        assertStoredDemoUser("alice", Role.DEVELOPER);
        assertStoredDemoUser("bob", Role.DEVELOPER);
        signInAndOut("admin");
        signInAndOut("rita");
        signInAndOut("alice");
        signInAndOut("bob");
    }

    @Test
    void repeatedLoadAgainstSqliteIsRefusedWithoutDuplicates() throws SQLException {
        demoDataService.load();

        DuplicateException refused = assertThrows(DuplicateException.class, demoDataService::load);

        assertEquals(ALREADY_LOADED, refused.getMessage());
        assertEquals(4, userCount());
    }

    @Test
    void midTransactionInsertFailureRollsBackAllDemoUsers() throws SQLException {
        createAliceInsertFailureTrigger();

        assertThrows(DataAccessException.class, demoDataService::load);

        assertEquals(0, userCount());
        assertFalse(users.existsByUsername("admin"));
        assertFalse(users.existsByUsername("rita"));
        assertFalse(users.existsByUsername("alice"));
        assertFalse(users.existsByUsername("bob"));
    }

    private void assertStoredDemoUser(String username, Role role) throws SQLException {
        try (PreparedStatement statement = connectionProvider.connection().prepareStatement(
                "SELECT role, is_active, password_hash FROM users WHERE username = ?")) {
            statement.setString(1, username);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                assertEquals(role.name(), resultSet.getString("role"));
                assertEquals(1, resultSet.getInt("is_active"));
                String passwordHash = resultSet.getString("password_hash");
                assertFalse(passwordHash.isBlank());
                assertTrue(isPbkdf2Encoded(passwordHash));
                assertFalse(DEMO_PASSWORDS.containsValue(passwordHash));
            }
        }
    }

    private void signInAndOut(String username) {
        char[] password = DEMO_PASSWORDS.get(username).toCharArray();
        try {
            User signedIn = authService.login(username, password);
            assertEquals(username, signedIn.username());
            assertTrue(session.isSignedIn());
            authService.logout();
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    private void createAliceInsertFailureTrigger() throws SQLException {
        try (Statement statement = connectionProvider.connection().createStatement()) {
            statement.execute("""
                    CREATE TRIGGER fail_alice_insert
                    BEFORE INSERT ON users
                    WHEN NEW.username = 'alice'
                    BEGIN
                      SELECT RAISE(ABORT, 'forced alice insert failure');
                    END;
                    """);
        }
    }

    private int userCount() throws SQLException {
        try (Statement statement = connectionProvider.connection().createStatement();
                ResultSet resultSet = statement.executeQuery("SELECT COUNT(*) FROM users")) {
            assertTrue(resultSet.next());
            return resultSet.getInt(1);
        }
    }

    private static boolean isPbkdf2Encoded(String passwordHash) {
        String[] parts = passwordHash.split(":", -1);
        return parts.length == 3 && !parts[0].isBlank() && !parts[1].isBlank() && !parts[2].isBlank();
    }

    private static Map<String, String> demoPasswords() {
        Map<String, String> passwords = new LinkedHashMap<>();
        passwords.put("admin", "admin-demo-123");
        passwords.put("rita", "rita-demo-123");
        passwords.put("alice", "alice-demo-123");
        passwords.put("bob", "bob-demo-123");
        return Map.copyOf(passwords);
    }
}
