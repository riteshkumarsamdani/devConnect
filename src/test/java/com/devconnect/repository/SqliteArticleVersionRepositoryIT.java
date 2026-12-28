package com.devconnect.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.ArticleVersion;
import com.devconnect.domain.Category;
import com.devconnect.domain.User;
import com.devconnect.exception.DataAccessException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.DatabaseInitializer;
import com.devconnect.repository.sqlite.SqliteArticleRepository;
import com.devconnect.repository.sqlite.SqliteArticleVersionRepository;
import com.devconnect.repository.sqlite.SqliteCategoryRepository;
import com.devconnect.repository.sqlite.SqliteUserRepository;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SqliteArticleVersionRepositoryIT {

    private static final LocalDateTime SAVED_AT = LocalDateTime.of(2026, 12, 22, 9, 15);
    private static final LocalDateTime LATER_SAVED_AT = LocalDateTime.of(2026, 12, 22, 11, 45);
    private static final int UNKNOWN_ID = 999;

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private SqliteArticleVersionRepository versions;
    private User alice;
    private User bob;
    private int articleId;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("article-version-repository-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        SqliteUserRepository users = new SqliteUserRepository(connectionProvider);
        SqliteCategoryRepository categories = new SqliteCategoryRepository(connectionProvider);
        SqliteArticleRepository articles = new SqliteArticleRepository(connectionProvider);
        versions = new SqliteArticleVersionRepository(connectionProvider);
        alice = users.save(RepositoryFixtures.unsavedAlice());
        bob = users.save(RepositoryFixtures.unsavedUser("bob", "bob@devconnect.local"));
        Category sql = categories.findByName("SQL").orElseThrow();
        articleId = articles.insert(RepositoryFixtures.unsavedArticle(alice, sql));
    }

    @AfterEach
    void tearDown() {
        connectionProvider.close();
    }

    @Test
    void insertAndFindRoundTripAVersion() throws SQLException {
        ArticleVersion saved = versions.insert(unsavedVersion(1, alice, "Initial snapshot", SAVED_AT));

        ArticleVersion loaded = versions.find(articleId, 1).orElseThrow();

        assertEquals(1, saved.id());
        assertVersionFields(saved, loaded);
        assertStoredVersion(saved);
        assertFalse(connectionProvider.connection().isClosed());
    }

    @Test
    void findByArticleReturnsVersionsOrderedByVersionNumber() {
        versions.insert(unsavedVersion(2, bob, "Second snapshot", LATER_SAVED_AT));
        versions.insert(unsavedVersion(1, alice, "First snapshot", SAVED_AT));
        versions.insert(unsavedVersion(3, alice, "Third snapshot", LATER_SAVED_AT.plusHours(1)));

        List<ArticleVersion> history = versions.findByArticle(articleId);

        assertEquals(List.of(1, 2, 3), history.stream().map(ArticleVersion::versionNumber).toList());
        assertEquals("First snapshot", history.getFirst().snapshot());
        assertEquals("Third snapshot", history.getLast().snapshot());
        assertThrows(UnsupportedOperationException.class, () -> history.add(history.getFirst()));
    }

    @Test
    void missingVersionReturnsEmpty() {
        versions.insert(unsavedVersion(1, alice, "Initial snapshot", SAVED_AT));

        assertTrue(versions.find(articleId, 2).isEmpty());
        assertTrue(versions.find(UNKNOWN_ID, 1).isEmpty());
        assertTrue(versions.findByArticle(UNKNOWN_ID).isEmpty());
    }

    @Test
    void insertPersistsAndReconstructsEveryDomainField() throws SQLException {
        ArticleVersion incoming = new ArticleVersion(
                0,
                articleId,
                1,
                "Title: Nightly batch deadlock",
                "Clarified lock order",
                bob,
                SAVED_AT);

        ArticleVersion saved = versions.insert(incoming);
        ArticleVersion loaded = versions.find(articleId, 1).orElseThrow();

        assertEquals(saved.id(), loaded.id());
        assertEquals(articleId, loaded.articleId());
        assertEquals(1, loaded.versionNumber());
        assertEquals("Title: Nightly batch deadlock", loaded.snapshot());
        assertEquals("Clarified lock order", loaded.changeNote());
        assertEquals(bob, loaded.editor());
        assertEquals(bob.fullName(), loaded.editor().fullName());
        assertEquals(bob.email(), loaded.editor().email());
        assertEquals(SAVED_AT, loaded.savedAt());
        assertStoredVersion(saved);
    }

    @Test
    void duplicateArticleAndVersionNumberIsRejected() throws SQLException {
        versions.insert(unsavedVersion(1, alice, "Initial snapshot", SAVED_AT));

        DataAccessException exception = assertThrows(
                DataAccessException.class,
                () -> versions.insert(unsavedVersion(1, bob, "Conflicting snapshot", LATER_SAVED_AT)));

        assertSafeFailure(exception);
        assertEquals(1, versionCount());
        assertEquals("Initial snapshot", versions.find(articleId, 1).orElseThrow().snapshot());
    }

    @Test
    void databaseErrorsAreWrappedWithoutExposingSql() throws SQLException {
        dropVersionsTable();

        DataAccessException exception = assertThrows(
                DataAccessException.class, () -> versions.findByArticle(articleId));

        assertSafeFailure(exception);
        assertEquals("Article versions could not be loaded.", exception.getMessage());
    }

    @Test
    void historyRecordsCannotBeUpdatedOrDeletedThroughTheRepositoryApi() {
        List<String> interfaceMethods = Arrays.stream(ArticleVersionRepository.class.getDeclaredMethods())
                .map(Method::getName)
                .sorted()
                .toList();
        List<String> mutatingMethods = Arrays.stream(SqliteArticleVersionRepository.class.getDeclaredMethods())
                .map(Method::getName)
                .filter(SqliteArticleVersionRepositoryIT::isMutatingHistoryMethod)
                .toList();

        assertEquals(List.of("find", "findByArticle", "insert"), interfaceMethods);
        assertTrue(mutatingMethods.isEmpty());
    }

    private static boolean isMutatingHistoryMethod(String methodName) {
        return methodName.startsWith("update") || methodName.startsWith("delete");
    }

    private ArticleVersion unsavedVersion(int versionNumber, User editor, String snapshot, LocalDateTime savedAt) {
        return new ArticleVersion(
                0, articleId, versionNumber, snapshot, "Clarified lock order", editor, savedAt);
    }

    private void assertVersionFields(ArticleVersion expected, ArticleVersion actual) {
        assertEquals(expected.id(), actual.id());
        assertEquals(expected.articleId(), actual.articleId());
        assertEquals(expected.versionNumber(), actual.versionNumber());
        assertEquals(expected.snapshot(), actual.snapshot());
        assertEquals(expected.changeNote(), actual.changeNote());
        assertEquals(expected.editor(), actual.editor());
        assertEquals(expected.savedAt(), actual.savedAt());
    }

    private void assertStoredVersion(ArticleVersion expected) throws SQLException {
        String sql = """
                SELECT article_id, version_number, snapshot, change_note, editor_id, saved_at
                FROM article_versions WHERE id = ?
                """;
        try (PreparedStatement statement = connectionProvider.connection().prepareStatement(sql)) {
            statement.setInt(1, expected.id());
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                assertEquals(expected.articleId(), resultSet.getInt("article_id"));
                assertEquals(expected.versionNumber(), resultSet.getInt("version_number"));
                assertEquals(expected.snapshot(), resultSet.getString("snapshot"));
                assertEquals(expected.changeNote(), resultSet.getString("change_note"));
                assertEquals(expected.editor().id(), resultSet.getInt("editor_id"));
                assertEquals(expected.savedAt().toString(), resultSet.getString("saved_at"));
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

    private int versionCount() throws SQLException {
        try (Statement statement = connectionProvider.connection().createStatement();
                ResultSet resultSet = statement.executeQuery("SELECT COUNT(*) FROM article_versions")) {
            assertTrue(resultSet.next());
            return resultSet.getInt(1);
        }
    }

    private void dropVersionsTable() throws SQLException {
        try (Statement statement = connectionProvider.connection().createStatement()) {
            statement.execute("DROP TABLE article_versions");
        }
    }
}
