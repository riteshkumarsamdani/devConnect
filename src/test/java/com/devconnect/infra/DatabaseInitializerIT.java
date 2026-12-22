package com.devconnect.infra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.exception.DataAccessException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DatabaseInitializerIT {

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private DatabaseInitializer databaseInitializer;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("initializer-it.db"));
        databaseInitializer = new DatabaseInitializer(connectionProvider);
    }

    @AfterEach
    void tearDown() {
        connectionProvider.close();
    }

    @Test
    void initializeRestoresAutoCommitAfterSuccess() throws SQLException {
        databaseInitializer.initialize();

        assertTrue(connectionProvider.connection().getAutoCommit());
        assertEquals(8, categoryCount());
    }

    @Test
    void initializeDoesNotCommitAnExistingTransaction() throws SQLException {
        databaseInitializer.initialize();
        Connection connection = connectionProvider.connection();
        connection.setAutoCommit(false);
        insertUser(connection, "alice");

        databaseInitializer.initialize();

        assertFalse(connection.getAutoCommit());
        connection.rollback();
        connection.setAutoCommit(true);
        assertEquals(0, userCount());
    }

    @Test
    void failedInitializationRollsBackAndRestoresAutoCommit() throws SQLException {
        Connection connection = connectionProvider.connection();
        try (Statement statement = connection.createStatement()) {
            statement.execute("CREATE TABLE categories (id INTEGER PRIMARY KEY)");
        }

        assertThrows(DataAccessException.class, databaseInitializer::initialize);

        assertTrue(connection.getAutoCommit());
        assertFalse(tableExists("users"));
        assertEquals(0, categoryCount());
    }

    private void insertUser(Connection connection, String username) throws SQLException {
        String sql = "INSERT INTO users (full_name, username, email, password_hash, role) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, username + " Example");
            statement.setString(2, username);
            statement.setString(3, username + "@devconnect.local");
            statement.setString(4, "stored-hash");
            statement.setString(5, "DEVELOPER");
            statement.executeUpdate();
        }
    }

    private int userCount() throws SQLException {
        return count("SELECT COUNT(*) FROM users");
    }

    private int categoryCount() throws SQLException {
        return count("SELECT COUNT(*) FROM categories");
    }

    private int count(String sql) throws SQLException {
        try (Statement statement = connectionProvider.connection().createStatement();
                ResultSet resultSet = statement.executeQuery(sql)) {
            assertTrue(resultSet.next());
            return resultSet.getInt(1);
        }
    }

    private boolean tableExists(String tableName) throws SQLException {
        String sql = "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?";
        try (PreparedStatement statement = connectionProvider.connection().prepareStatement(sql)) {
            statement.setString(1, tableName);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        }
    }
}
