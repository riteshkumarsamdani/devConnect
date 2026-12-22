package com.devconnect.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Category;
import com.devconnect.exception.DataAccessException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.DatabaseInitializer;
import com.devconnect.repository.sqlite.SqliteCategoryRepository;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SqliteCategoryRepositoryIT {

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private SqliteCategoryRepository categories;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("category-repository-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        categories = new SqliteCategoryRepository(connectionProvider);
    }

    @AfterEach
    void tearDown() {
        connectionProvider.close();
    }

    @Test
    void findAllReturnsSeededCategoriesOrderedByName() {
        List<Category> listed = categories.findAll();
        List<String> names = listed.stream().map(Category::name).toList();
        List<String> orderedNames = new ArrayList<>(names);
        orderedNames.sort(String.CASE_INSENSITIVE_ORDER);

        assertEquals(8, listed.size());
        assertEquals(orderedNames, names);
        assertTrue(names.contains("SQL"));
        assertThrows(UnsupportedOperationException.class, () -> listed.add(new Category(0, "Kotlin")));
    }

    @Test
    void findByIdReturnsTheStoredCategory() {
        Category sql = categories.findByName("SQL").orElseThrow();

        Category loaded = categories.findById(sql.id()).orElseThrow();

        assertEquals(sql.id(), loaded.id());
        assertEquals("SQL", loaded.name());
    }

    @Test
    void findByNameIgnoresCaseAndSurroundingWhitespace() {
        Category found = categories.findByName(" sql ").orElseThrow();

        assertEquals("SQL", found.name());
    }

    @Test
    void saveAssignsAGeneratedIdAndPersistsTheName() throws SQLException {
        Category saved = categories.save(RepositoryFixtures.unsavedCategory("Kotlin"));

        Category loaded = categories.findById(saved.id()).orElseThrow();

        assertTrue(saved.id() > 0);
        assertEquals("Kotlin", loaded.name());
        assertEquals("Kotlin", storedCategoryName(saved.id()));
        assertEquals(9, categoryCount());
    }

    @Test
    void missingCategoriesReturnEmptyResults() {
        assertTrue(categories.findById(999).isEmpty());
        assertTrue(categories.findByName("Kotlin").isEmpty());
    }

    @Test
    void duplicateCategoryNamesThatDifferOnlyByCaseAreRejected() throws SQLException {
        DataAccessException exception = assertThrows(
                DataAccessException.class,
                () -> categories.save(RepositoryFixtures.unsavedCategory("sql")));

        assertFalse(exception.getMessage().toLowerCase().contains("insert"));
        assertInstanceOf(SQLException.class, exception.getCause());
        assertEquals(1, categoryCountNamed("SQL"));
        assertEquals(8, categoryCount());
    }

    private String storedCategoryName(int categoryId) throws SQLException {
        try (PreparedStatement statement =
                connectionProvider.connection().prepareStatement("SELECT name FROM categories WHERE id = ?")) {
            statement.setInt(1, categoryId);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getString(1);
            }
        }
    }

    private int categoryCount() throws SQLException {
        try (Statement statement = connectionProvider.connection().createStatement();
                ResultSet resultSet = statement.executeQuery("SELECT COUNT(*) FROM categories")) {
            assertTrue(resultSet.next());
            return resultSet.getInt(1);
        }
    }

    private int categoryCountNamed(String name) throws SQLException {
        try (PreparedStatement statement = connectionProvider
                .connection()
                .prepareStatement("SELECT COUNT(*) FROM categories WHERE name = ? COLLATE NOCASE")) {
            statement.setString(1, name);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getInt(1);
            }
        }
    }
}
