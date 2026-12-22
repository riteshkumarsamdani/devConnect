package com.devconnect.infra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.exception.DataAccessException;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SqlExecutorIT {

    private static final String FIND_BY_NAME = "SELECT name FROM samples WHERE name = ?";
    private static final String FAILURE_MESSAGE = "The sample row could not be loaded.";

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private SqlExecutor sqlExecutor;

    @BeforeEach
    void setUp() throws SQLException {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("sql-executor-it.db"));
        sqlExecutor = new SqlExecutor(connectionProvider);
        createSamplesTable();
    }

    @AfterEach
    void tearDown() {
        connectionProvider.close();
    }

    @Test
    void queryOneReturnsEmptyWhenNoRowExists() throws SQLException {
        Optional<String> found = sqlExecutor.queryOne(
                FIND_BY_NAME, FAILURE_MESSAGE, resultSet -> resultSet.getString("name"), "missing");

        assertTrue(found.isEmpty());
        assertFalse(connectionProvider.connection().isClosed());
    }

    @Test
    void queryOneReturnsTheSingleMatchingRow() throws SQLException {
        insertSample("alice");

        Optional<String> found = sqlExecutor.queryOne(
                FIND_BY_NAME, FAILURE_MESSAGE, resultSet -> resultSet.getString("name"), "alice");

        assertEquals(Optional.of("alice"), found);
        assertFalse(connectionProvider.connection().isClosed());
    }

    @Test
    void queryOneRejectsMultipleMatchingRows() throws SQLException {
        insertSample("alice");
        insertSample("alice");

        DataAccessException exception = assertThrows(
                DataAccessException.class,
                () -> sqlExecutor.queryOne(
                        FIND_BY_NAME, FAILURE_MESSAGE, resultSet -> resultSet.getString("name"), "alice"));

        assertEquals(FAILURE_MESSAGE, exception.getMessage());
        assertFalse(connectionProvider.connection().isClosed());
    }

    private void createSamplesTable() throws SQLException {
        try (Statement statement = connectionProvider.connection().createStatement()) {
            statement.execute("CREATE TABLE samples (id INTEGER PRIMARY KEY, name TEXT NOT NULL)");
        }
    }

    private void insertSample(String name) throws SQLException {
        try (PreparedStatement statement =
                connectionProvider.connection().prepareStatement("INSERT INTO samples (name) VALUES (?)")) {
            statement.setString(1, name);
            statement.executeUpdate();
        }
    }
}
