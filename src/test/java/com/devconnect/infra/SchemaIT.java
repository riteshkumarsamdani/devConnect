package com.devconnect.infra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SchemaIT {

    private static final List<String> EXPECTED_TABLES = List.of(
            "users",
            "categories",
            "tags",
            "articles",
            "solutions",
            "code_snippets",
            "article_tags",
            "article_versions",
            "verifications",
            "ratings",
            "encounters",
            "article_contributors");

    private static final List<String> SEED_CATEGORIES = List.of(
            "Java",
            "C++",
            "SQL",
            "Embedded",
            "Git",
            "Build & Tooling",
            "Networking",
            "Other");

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private DatabaseInitializer databaseInitializer;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("schema-it.db"));
        databaseInitializer = new DatabaseInitializer(connectionProvider);
    }

    @AfterEach
    void tearDown() {
        connectionProvider.close();
    }

    @Test
    void initializeCreatesAllTwelveTables() throws SQLException {
        databaseInitializer.initialize();

        Set<String> tableNames = tableNames();

        assertEquals(Set.copyOf(EXPECTED_TABLES), tableNames);
    }

    @Test
    void initializeSeedsTheEightDefaultCategories() throws SQLException {
        databaseInitializer.initialize();

        List<String> categoryNames = categoryNames();

        assertEquals(SEED_CATEGORIES, categoryNames);
    }

    @Test
    void secondInitializationDoesNotDuplicateTablesOrCategoriesAndPreservesExistingData() throws SQLException {
        databaseInitializer.initialize();
        insertUser("alice", "alice@devconnect.local", "DEVELOPER");

        databaseInitializer.initialize();

        assertEquals(Set.copyOf(EXPECTED_TABLES), tableNames());
        assertEquals(SEED_CATEGORIES, categoryNames());
        assertEquals(1, countUsers());
        assertEquals("alice", singleUsername());
    }

    @Test
    void foreignKeyViolationIsRejectedAndForeignKeysStayEnabledOnEachNewConnection() throws SQLException {
        databaseInitializer.initialize();
        insertUser("alice", "alice@devconnect.local", "DEVELOPER");

        SQLException violation = assertThrows(
                SQLException.class,
                () -> insertArticle(999, 1));

        assertTrue(violation.getMessage().toLowerCase().contains("foreign key"));
        assertEquals(1, foreignKeysPragma());

        connectionProvider.close();
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("schema-it.db"));

        assertEquals(1, foreignKeysPragma());
    }

    @Test
    void checkConstraintsRejectInvalidRatingRoleAndVerificationStatus() throws SQLException {
        databaseInitializer.initialize();
        insertUser("alice", "alice@devconnect.local", "DEVELOPER");
        insertUser("rita", "rita@devconnect.local", "REVIEWER");
        int articleId = insertArticle(categoryId("SQL"), 1);

        assertThrows(SQLException.class, () -> insertRating(articleId, 2, 6));
        assertThrows(SQLException.class, () -> insertUser("guest", "guest@devconnect.local", "GUEST"));
        assertThrows(SQLException.class, () -> insertArticleWithStatus(categoryId("SQL"), 1, "DONE"));
    }

    @Test
    void checkConstraintsRejectVersionNumbersBelowOne() throws SQLException {
        databaseInitializer.initialize();
        insertUser("alice", "alice@devconnect.local", "DEVELOPER");
        int articleId = insertArticle(categoryId("SQL"), 1);

        assertThrows(SQLException.class, () -> insertArticleWithVersion(categoryId("SQL"), 1, 0));
        assertThrows(SQLException.class, () -> insertArticleVersion(articleId, 0, 1));
    }

    @Test
    void compositeUniqueConstraintsRejectDuplicateChildRows() throws SQLException {
        databaseInitializer.initialize();
        insertUser("alice", "alice@devconnect.local", "DEVELOPER");
        insertUser("bob", "bob@devconnect.local", "DEVELOPER");
        int articleId = insertArticle(categoryId("SQL"), 1);
        int tagId = insertTag("deadlock");

        insertArticleTag(articleId, tagId);
        insertArticleVersion(articleId, 1, 1);
        insertRating(articleId, 2, 4);
        insertEncounter(articleId, 2, "2026-12-22");
        insertContributor(articleId, 2, "2026-12-22T10:00:00");

        assertThrows(SQLException.class, () -> insertArticleTag(articleId, tagId));
        assertThrows(SQLException.class, () -> insertArticleVersion(articleId, 1, 1));
        assertThrows(SQLException.class, () -> insertRating(articleId, 2, 5));
        assertThrows(SQLException.class, () -> insertEncounter(articleId, 2, "2026-12-22"));
        assertThrows(SQLException.class, () -> insertContributor(articleId, 2, "2026-12-23T10:00:00"));
    }

    @Test
    void categoryNamesAreUniqueIgnoringCase() throws SQLException {
        databaseInitializer.initialize();

        SQLException duplicate = assertThrows(SQLException.class, () -> insertCategory("sql"));

        assertTrue(duplicate.getMessage().toLowerCase().contains("unique"));
        assertEquals(1, countCategoriesNamed("SQL"));
    }

    private Set<String> tableNames() throws SQLException {
        Set<String> names = new HashSet<>();
        String sql = "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'";
        try (Statement statement = connection().createStatement();
                ResultSet resultSet = statement.executeQuery(sql)) {
            while (resultSet.next()) {
                names.add(resultSet.getString(1));
            }
        }
        return names;
    }

    private List<String> categoryNames() throws SQLException {
        List<String> names = new ArrayList<>();
        try (Statement statement = connection().createStatement();
                ResultSet resultSet = statement.executeQuery("SELECT name FROM categories ORDER BY id")) {
            while (resultSet.next()) {
                names.add(resultSet.getString(1));
            }
        }
        return names;
    }

    private int categoryId(String name) throws SQLException {
        try (PreparedStatement statement = connection().prepareStatement("SELECT id FROM categories WHERE name = ?")) {
            statement.setString(1, name);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getInt(1);
            }
        }
    }

    private int countUsers() throws SQLException {
        try (Statement statement = connection().createStatement();
                ResultSet resultSet = statement.executeQuery("SELECT COUNT(*) FROM users")) {
            assertTrue(resultSet.next());
            return resultSet.getInt(1);
        }
    }

    private int countCategoriesNamed(String name) throws SQLException {
        try (PreparedStatement statement =
                connection().prepareStatement("SELECT COUNT(*) FROM categories WHERE name = ? COLLATE NOCASE")) {
            statement.setString(1, name);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getInt(1);
            }
        }
    }

    private String singleUsername() throws SQLException {
        try (Statement statement = connection().createStatement();
                ResultSet resultSet = statement.executeQuery("SELECT username FROM users")) {
            assertTrue(resultSet.next());
            return resultSet.getString(1);
        }
    }

    private int foreignKeysPragma() throws SQLException {
        try (Statement statement = connection().createStatement();
                ResultSet resultSet = statement.executeQuery("PRAGMA foreign_keys")) {
            assertTrue(resultSet.next());
            return resultSet.getInt(1);
        }
    }

    private void insertUser(String username, String email, String role) throws SQLException {
        String sql = "INSERT INTO users (full_name, username, email, password_hash, role) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection().prepareStatement(sql)) {
            statement.setString(1, username + " Example");
            statement.setString(2, username);
            statement.setString(3, email);
            statement.setString(4, "stored-hash-" + username);
            statement.setString(5, role);
            statement.executeUpdate();
        }
    }

    private void insertCategory(String name) throws SQLException {
        try (PreparedStatement statement = connection().prepareStatement("INSERT INTO categories (name) VALUES (?)")) {
            statement.setString(1, name);
            statement.executeUpdate();
        }
    }

    private int insertTag(String name) throws SQLException {
        try (PreparedStatement statement = connection().prepareStatement(
                "INSERT INTO tags (name) VALUES (?)", Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, name);
            statement.executeUpdate();
            return generatedId(statement);
        }
    }

    private int insertArticle(int categoryId, int authorId) throws SQLException {
        return insertArticleWithStatus(categoryId, authorId, "UNVERIFIED");
    }

    private int insertArticleWithStatus(int categoryId, int authorId, String status) throws SQLException {
        return insertArticle(categoryId, authorId, status, 1);
    }

    private int insertArticleWithVersion(int categoryId, int authorId, int currentVersion) throws SQLException {
        return insertArticle(categoryId, authorId, "UNVERIFIED", currentVersion);
    }

    private int insertArticle(int categoryId, int authorId, String status, int currentVersion) throws SQLException {
        String sql = """
                INSERT INTO articles (
                  title, category_id, problem_description, troubleshooting_steps,
                  verification_status, author_id, current_version, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (PreparedStatement statement = connection().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, "Nightly batch deadlock");
            statement.setInt(2, categoryId);
            statement.setString(3, "Two updates wait on each other.");
            statement.setString(4, "Lock the parent row first.");
            statement.setString(5, status);
            statement.setInt(6, authorId);
            statement.setInt(7, currentVersion);
            statement.setString(8, "2026-12-22T10:00:00");
            statement.setString(9, "2026-12-22T10:00:00");
            statement.executeUpdate();
            return generatedId(statement);
        }
    }

    private void insertArticleTag(int articleId, int tagId) throws SQLException {
        try (PreparedStatement statement =
                connection().prepareStatement("INSERT INTO article_tags (article_id, tag_id) VALUES (?, ?)")) {
            statement.setInt(1, articleId);
            statement.setInt(2, tagId);
            statement.executeUpdate();
        }
    }

    private void insertArticleVersion(int articleId, int versionNumber, int editorId) throws SQLException {
        String sql = """
                INSERT INTO article_versions (
                  article_id, version_number, snapshot, change_note, editor_id, saved_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """;
        try (PreparedStatement statement = connection().prepareStatement(sql)) {
            statement.setInt(1, articleId);
            statement.setInt(2, versionNumber);
            statement.setString(3, "Title: Nightly batch deadlock");
            statement.setString(4, "Initial save");
            statement.setInt(5, editorId);
            statement.setString(6, "2026-12-22T10:00:00");
            statement.executeUpdate();
        }
    }

    private void insertRating(int articleId, int userId, int score) throws SQLException {
        String sql = "INSERT INTO ratings (article_id, user_id, score, updated_at) VALUES (?, ?, ?, ?)";
        try (PreparedStatement statement = connection().prepareStatement(sql)) {
            statement.setInt(1, articleId);
            statement.setInt(2, userId);
            statement.setInt(3, score);
            statement.setString(4, "2026-12-22T10:00:00");
            statement.executeUpdate();
        }
    }

    private void insertEncounter(int articleId, int userId, String encounteredOn) throws SQLException {
        String sql = "INSERT INTO encounters (article_id, user_id, encountered_on) VALUES (?, ?, ?)";
        try (PreparedStatement statement = connection().prepareStatement(sql)) {
            statement.setInt(1, articleId);
            statement.setInt(2, userId);
            statement.setString(3, encounteredOn);
            statement.executeUpdate();
        }
    }

    private void insertContributor(int articleId, int userId, String firstContributedAt) throws SQLException {
        String sql = "INSERT INTO article_contributors (article_id, user_id, first_contributed_at) VALUES (?, ?, ?)";
        try (PreparedStatement statement = connection().prepareStatement(sql)) {
            statement.setInt(1, articleId);
            statement.setInt(2, userId);
            statement.setString(3, firstContributedAt);
            statement.executeUpdate();
        }
    }

    private int generatedId(PreparedStatement statement) throws SQLException {
        try (ResultSet keys = statement.getGeneratedKeys()) {
            assertTrue(keys.next());
            return keys.getInt(1);
        }
    }

    private Connection connection() {
        return connectionProvider.connection();
    }
}
