package com.devconnect.infra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.exception.DataAccessException;
import com.devconnect.repository.sqlite.SqliteUserRepository;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JdbcTransactionManagerIT {

    private static final String WORK_FAILED = "Work failed.";

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private SqliteUserRepository users;
    private JdbcTransactionManager transactions;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("transaction-manager-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        users = new SqliteUserRepository(connectionProvider);
        transactions = new JdbcTransactionManager(connectionProvider);
    }

    @AfterEach
    void tearDown() {
        connectionProvider.close();
    }

    @Test
    void failedWorkRollsBackBothInserts() throws SQLException {
        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> transactions.inTransaction(() -> {
                    insertAliceAndBob();
                    throw new IllegalStateException(WORK_FAILED);
                }));

        assertEquals(WORK_FAILED, exception.getMessage());
        assertEquals(0, userCount());
    }

    @Test
    void successfulWorkCommitsBothInserts() throws SQLException {
        transactions.inTransaction(this::insertAliceAndBob);

        assertEquals(2, userCount());
        assertTrue(users.findByUsername("Alice").isPresent());
        assertTrue(users.findByUsername("bob").isPresent());
    }

    @Test
    void nestedTransactionJoinsTheOuterTransaction() throws SQLException {
        transactions.inTransaction(() -> {
            users.save(unsavedAlice());
            transactions.inTransaction(() -> users.save(unsavedBob()));
        });

        assertEquals(2, userCount());
    }

    @Test
    void nestedTransactionDoesNotCommitIndependently() throws SQLException {
        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> transactions.inTransaction(() -> {
                    users.save(unsavedAlice());
                    transactions.inTransaction(() -> users.save(unsavedBob()));
                    throw new IllegalStateException(WORK_FAILED);
                }));

        assertEquals(WORK_FAILED, exception.getMessage());
        assertEquals(0, userCount());
    }

    @Test
    void nestedFailureMarksTheOuterTransactionRollbackOnlyEvenWhenCaught() throws SQLException {
        DataAccessException exception = assertThrows(
                DataAccessException.class,
                () -> transactions.inTransaction(() -> {
                    users.save(unsavedAlice());
                    try {
                        transactions.inTransaction(() -> {
                            users.save(unsavedBob());
                            throw new IllegalStateException(WORK_FAILED);
                        });
                    } catch (IllegalStateException ignored) {
                        users.save(unsavedUser("cara"));
                    }
                }));

        assertEquals("The transaction was rolled back because an inner operation failed.", exception.getMessage());
        assertEquals(0, userCount());
    }

    @Test
    void originalAutoCommitIsRestoredAfterSuccess() throws SQLException {
        Connection connection = connectionProvider.connection();
        assertTrue(connection.getAutoCommit());

        transactions.inTransaction(this::insertAliceAndBob);

        assertTrue(connection.getAutoCommit());
        assertEquals(2, userCount());
    }

    @Test
    void originalAutoCommitIsRestoredAfterFailure() throws SQLException {
        Connection connection = connectionProvider.connection();
        assertTrue(connection.getAutoCommit());

        assertThrows(
                IllegalStateException.class,
                () -> transactions.inTransaction(() -> {
                    insertAliceAndBob();
                    throw new IllegalStateException(WORK_FAILED);
                }));

        assertTrue(connection.getAutoCommit());
        assertEquals(0, userCount());
    }

    @Test
    void rollbackFailureDoesNotReplaceTheOriginalApplicationException() throws SQLException {
        Path databaseFile = tempDirectory.resolve("transaction-rollback-it.db");
        ConnectionProvider failingRollbackProvider = providerWithFailingRollback(databaseFile);
        new DatabaseInitializer(failingRollbackProvider).initialize();
        SqliteUserRepository failingUsers = new SqliteUserRepository(failingRollbackProvider);
        JdbcTransactionManager failingTransactions = new JdbcTransactionManager(failingRollbackProvider);

        try {
            IllegalStateException exception = assertThrows(
                    IllegalStateException.class,
                    () -> failingTransactions.inTransaction(() -> {
                        failingUsers.save(unsavedAlice());
                        throw new IllegalStateException(WORK_FAILED);
                    }));

            assertEquals(WORK_FAILED, exception.getMessage());
            assertTrue(hasSuppressedSqlException(exception));
            assertTrue(hasSuppressedMessage(
                    exception,
                    "The transaction rollback could not be confirmed. Auto-commit was left disabled."));
            assertFalse(failingRollbackProvider.connection().getAutoCommit());
            assertFalse(failingRollbackProvider.connection().isClosed());
            assertEquals(0, committedUserCount(databaseFile));
        } finally {
            failingRollbackProvider.close();
        }
    }

    @Test
    void unconfirmedRollbackRejectsASubsequentTransactionWithoutRunningItsWork() throws SQLException {
        Path databaseFile = tempDirectory.resolve("transaction-unsafe-it.db");
        ConnectionProvider failingRollbackProvider = providerWithFailingRollback(databaseFile);
        new DatabaseInitializer(failingRollbackProvider).initialize();
        SqliteUserRepository failingUsers = new SqliteUserRepository(failingRollbackProvider);
        JdbcTransactionManager failingTransactions = new JdbcTransactionManager(failingRollbackProvider);
        AtomicBoolean subsequentWorkRan = new AtomicBoolean(false);

        try {
            IllegalStateException originalFailure = assertThrows(
                    IllegalStateException.class,
                    () -> failingTransactions.inTransaction(() -> {
                        failingUsers.save(unsavedAlice());
                        throw new IllegalStateException(WORK_FAILED);
                    }));

            DataAccessException rejected = assertThrows(
                    DataAccessException.class,
                    () -> failingTransactions.inTransaction(() -> {
                        subsequentWorkRan.set(true);
                        failingUsers.save(unsavedBob());
                    }));

            assertEquals(WORK_FAILED, originalFailure.getMessage());
            assertTrue(hasSuppressedSqlException(originalFailure));
            assertEquals(
                    "The database connection is unsafe after an unconfirmed rollback.",
                    rejected.getMessage());
            assertFalse(subsequentWorkRan.get());
            assertFalse(failingRollbackProvider.connection().getAutoCommit());
            assertEquals(0, committedUserCount(databaseFile));
        } finally {
            failingRollbackProvider.close();
        }
    }

    @Test
    void connectionRemainsOpenAfterTransactionCompletion() throws SQLException {
        transactions.inTransaction(this::insertAliceAndBob);
        assertFalse(connectionProvider.connection().isClosed());

        assertThrows(
                IllegalStateException.class,
                () -> transactions.inTransaction(() -> {
                    throw new IllegalStateException(WORK_FAILED);
                }));

        assertFalse(connectionProvider.connection().isClosed());
        assertTrue(connectionProvider.hasOpenConnection());
    }

    @Test
    void openExternalTransactionIsNotCommittedByTheManager() throws SQLException {
        Connection connection = connectionProvider.connection();
        connection.setAutoCommit(false);

        transactions.inTransaction(() -> users.save(unsavedAlice()));

        assertFalse(connection.getAutoCommit());
        connection.rollback();
        connection.setAutoCommit(true);
        assertEquals(0, userCount());
    }

    @Test
    void participatingTransactionReportsCaughtNestedFailureWithoutTakingOwnership() throws SQLException {
        Connection connection = connectionProvider.connection();
        connection.setAutoCommit(false);
        users.save(unsavedAlice());

        DataAccessException exception = assertThrows(
                DataAccessException.class,
                () -> transactions.inTransaction(() -> {
                    try {
                        transactions.inTransaction(() -> {
                            users.save(unsavedBob());
                            throw new IllegalStateException(WORK_FAILED);
                        });
                    } catch (IllegalStateException ignored) {
                        users.save(unsavedUser("cara"));
                    }
                }));

        assertEquals(
                "The operation cannot be considered successful because an inner operation failed. "
                        + "The external transaction was left unchanged.",
                exception.getMessage());
        assertFalse(connection.getAutoCommit());
        assertEquals(3, userCount());
        connection.rollback();
        connection.setAutoCommit(true);
        assertEquals(0, userCount());
    }

    @Test
    void rollbackOnlyFailureCaughtOutsideTheManagerDoesNotCommitAnExternalTransaction() throws SQLException {
        Path databaseFile = tempDirectory.resolve("transaction-manager-it.db");
        Connection connection = connectionProvider.connection();
        connection.setAutoCommit(false);
        users.save(unsavedAlice());

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> transactions.inTransaction(() -> {
                    users.save(unsavedBob());
                    transactions.inTransaction(() -> {
                        throw new IllegalStateException(WORK_FAILED);
                    });
                }));

        assertEquals(WORK_FAILED, exception.getMessage());

        assertFalse(connection.getAutoCommit());
        assertEquals(2, userCount());
        assertEquals(0, committedUserCount(databaseFile));
        connection.rollback();
        connection.setAutoCommit(true);
        assertEquals(0, userCount());
    }

    private void insertAliceAndBob() {
        users.save(unsavedAlice());
        users.save(unsavedBob());
    }

    private ConnectionProvider providerWithFailingRollback(Path databaseFile) {
        return new ConnectionProvider(databaseFile, jdbcUrl -> connectionFailingOnRollback(jdbcUrl));
    }

    private static Connection connectionFailingOnRollback(String jdbcUrl) throws SQLException {
        Connection realConnection = DriverManager.getConnection(jdbcUrl);
        return (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(),
                new Class<?>[] {Connection.class},
                (proxy, method, args) -> {
                    if ("rollback".equals(method.getName())) {
                        throw new SQLException("Rollback failed.");
                    }
                    try {
                        return method.invoke(realConnection, args);
                    } catch (InvocationTargetException exception) {
                        throw exception.getCause();
                    }
                });
    }

    private int userCount() throws SQLException {
        return userCount(connectionProvider);
    }

    private int committedUserCount(Path databaseFile) throws SQLException {
        ConnectionProvider observer = new ConnectionProvider(databaseFile);
        try {
            return userCount(observer);
        } finally {
            observer.close();
        }
    }

    private static int userCount(ConnectionProvider provider) throws SQLException {
        try (Statement statement = provider.connection().createStatement();
                ResultSet resultSet = statement.executeQuery("SELECT COUNT(*) FROM users")) {
            assertTrue(resultSet.next());
            return resultSet.getInt(1);
        }
    }

    private static boolean hasSuppressedSqlException(Throwable failure) {
        for (Throwable suppressed : failure.getSuppressed()) {
            if (suppressed instanceof SQLException) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasSuppressedMessage(Throwable failure, String message) {
        for (Throwable suppressed : failure.getSuppressed()) {
            if (message.equals(suppressed.getMessage())) {
                return true;
            }
        }
        return false;
    }

    private static User unsavedAlice() {
        return unsavedUser("Alice");
    }

    private static User unsavedBob() {
        return unsavedUser("bob");
    }

    private static User unsavedUser(String username) {
        return new User(
                0,
                username + " Example",
                username,
                username + "@devconnect.local",
                "stored-hash-" + username,
                Role.DEVELOPER,
                true);
    }
}
