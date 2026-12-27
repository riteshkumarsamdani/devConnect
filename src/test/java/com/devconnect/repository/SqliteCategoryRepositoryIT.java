package com.devconnect.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Category;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.NotFoundException;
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
    void renameUpdatesNameAndKeepsSameIdSoExistingArticlesShowNewName() throws SQLException {
        Category buildAndTooling = categories.findByName("Build & Tooling").orElseThrow();
        int articleId = insertArticleForCategory(buildAndTooling.id());

        categories.rename(buildAndTooling.id(), "Build and Tooling");

        Category renamed = categories.findById(buildAndTooling.id()).orElseThrow();
        assertEquals(8, categoryCount());
        assertEquals(buildAndTooling.id(), renamed.id());
        assertEquals("Build and Tooling", renamed.name());
        assertTrue(categories.findByName("Build & Tooling").isEmpty());
        assertEquals("Build and Tooling", joinedCategoryName(articleId));
    }

    @Test
    void renameAllowsChangingOnlyCaseOfSameCategory() throws SQLException {
        Category sql = categories.findByName("SQL").orElseThrow();

        categories.rename(sql.id(), "Sql");

        Category renamed = categories.findById(sql.id()).orElseThrow();
        assertEquals(sql.id(), renamed.id());
        assertEquals("Sql", renamed.name());
        assertEquals(8, categoryCount());
    }

    @Test
    void renameThrowsNotFoundForMissingCategory() {
        NotFoundException exception = assertThrows(
                NotFoundException.class, () -> categories.rename(999, "Kotlin"));

        assertEquals("Category 999 was not found.", exception.getMessage());
    }

    @Test
    void renameToAnotherCategoryNameDifferingOnlyByCaseFails() throws SQLException {
        Category sql = categories.findByName("SQL").orElseThrow();

        DataAccessException exception = assertThrows(
                DataAccessException.class, () -> categories.rename(sql.id(), "java"));

        assertInstanceOf(SQLException.class, exception.getCause());
        assertEquals("SQL", categories.findById(sql.id()).orElseThrow().name());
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

    private int insertArticleForCategory(int categoryId) throws SQLException {
        int authorId;
        try (PreparedStatement userInsert = connectionProvider.connection().prepareStatement(
                "INSERT INTO users (full_name, username, email, password_hash, role, is_active) "
                        + "VALUES (?, ?, ?, ?, ?, ?)")) {
            userInsert.setString(1, "Alice Example");
            userInsert.setString(2, "alice");
            userInsert.setString(3, "alice@devconnect.local");
            userInsert.setString(4, "stored-hash");
            userInsert.setString(5, "DEVELOPER");
            userInsert.setInt(6, 1);
            userInsert.executeUpdate();
        }
        try (PreparedStatement userIdQuery = connectionProvider.connection().prepareStatement(
                "SELECT id FROM users WHERE username = ?")) {
            userIdQuery.setString(1, "alice");
            try (ResultSet resultSet = userIdQuery.executeQuery()) {
                assertTrue(resultSet.next());
                authorId = resultSet.getInt(1);
            }
        }
        try (PreparedStatement articleInsert = connectionProvider.connection().prepareStatement(
                "INSERT INTO articles (title, category_id, problem_description, environment, root_cause, "
                        + "troubleshooting_steps, verification_status, author_id, current_version, created_at, "
                        + "updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            articleInsert.setString(1, "Build tool cache miss");
            articleInsert.setInt(2, categoryId);
            articleInsert.setString(3, "Incremental builds rebuild everything.");
            articleInsert.setString(4, "Maven 3.9");
            articleInsert.setString(5, "Stale checksums");
            articleInsert.setString(6, "Clear the local cache.");
            articleInsert.setString(7, "UNVERIFIED");
            articleInsert.setInt(8, authorId);
            articleInsert.setInt(9, 1);
            articleInsert.setString(10, "2026-12-21 10:00");
            articleInsert.setString(11, "2026-12-21 10:00");
            articleInsert.executeUpdate();
        }
        try (Statement articleIdQuery = connectionProvider.connection().createStatement();
                ResultSet resultSet = articleIdQuery.executeQuery("SELECT MAX(id) FROM articles")) {
            assertTrue(resultSet.next());
            return resultSet.getInt(1);
        }
    }

    private String joinedCategoryName(int articleId) throws SQLException {
        try (PreparedStatement statement = connectionProvider.connection().prepareStatement(
                "SELECT categories.name FROM articles "
                        + "JOIN categories ON articles.category_id = categories.id WHERE articles.id = ?")) {
            statement.setInt(1, articleId);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getString(1);
            }
        }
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
