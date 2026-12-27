package com.devconnect.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Tag;
import com.devconnect.exception.DataAccessException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.DatabaseInitializer;
import com.devconnect.repository.sqlite.SqliteTagRepository;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SqliteTagRepositoryIT {

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private SqliteTagRepository tags;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("tag-repository-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        tags = new SqliteTagRepository(connectionProvider);
    }

    @AfterEach
    void tearDown() {
        connectionProvider.close();
    }

    @Test
    void findOrCreateInsertsANewTag() throws SQLException {
        Tag created = tags.findOrCreate("deadlock");

        assertEquals(1, created.id());
        assertEquals("deadlock", created.name());
        assertEquals(1, tagCount());
        assertEquals("deadlock", storedTagName(created.id()));
    }

    @Test
    void findOrCreateReturnsTheExistingTagWithoutAddingARow() throws SQLException {
        Tag created = tags.findOrCreate("deadlock");

        Tag reused = tags.findOrCreate("deadlock");

        assertEquals(created.id(), reused.id());
        assertEquals(1, tagCount());
    }

    @Test
    void repeatedFindOrCreateCallsReturnTheSameId() {
        Tag first = tags.findOrCreate("deadlock");
        Tag second = tags.findOrCreate("deadlock");
        Tag third = tags.findOrCreate("deadlock");

        assertEquals(first.id(), second.id());
        assertEquals(first.id(), third.id());
    }

    @Test
    void findOrCreateReusesATagThatDiffersOnlyByCaseOrWhitespace() throws SQLException {
        Tag created = tags.findOrCreate("Deadlock");

        Tag reused = tags.findOrCreate(" deadlock ");

        assertEquals(created.id(), reused.id());
        assertEquals("Deadlock", reused.name());
        assertEquals(1, tagCount());
        assertEquals(1, tagCountNamed("deadlock"));
    }

    @Test
    void databaseErrorsAreWrappedWithoutExposingSql() throws SQLException {
        dropTagsTable();

        DataAccessException exception = assertThrows(DataAccessException.class, () -> tags.findOrCreate("deadlock"));

        String message = exception.getMessage().toLowerCase();
        assertFalse(message.contains("insert"));
        assertFalse(message.contains("select"));
        assertFalse(message.contains("sqlite"));
        assertInstanceOf(SQLException.class, exception.getCause());
    }

    private int tagCount() throws SQLException {
        try (Statement statement = connectionProvider.connection().createStatement();
                ResultSet resultSet = statement.executeQuery("SELECT COUNT(*) FROM tags")) {
            assertTrue(resultSet.next());
            return resultSet.getInt(1);
        }
    }

    private int tagCountNamed(String name) throws SQLException {
        try (PreparedStatement statement =
                connectionProvider.connection().prepareStatement("SELECT COUNT(*) FROM tags WHERE name = ?")) {
            statement.setString(1, name);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getInt(1);
            }
        }
    }

    private String storedTagName(int tagId) throws SQLException {
        try (PreparedStatement statement =
                connectionProvider.connection().prepareStatement("SELECT name FROM tags WHERE id = ?")) {
            statement.setInt(1, tagId);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getString(1);
            }
        }
    }

    private void dropTagsTable() throws SQLException {
        try (Statement statement = connectionProvider.connection().createStatement()) {
            statement.execute("DROP TABLE tags");
        }
    }
}
