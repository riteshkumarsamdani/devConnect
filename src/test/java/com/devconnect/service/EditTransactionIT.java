package com.devconnect.service;

import java.time.Clock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.Category;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ArticleDetails;
import com.devconnect.dto.ArticleEdit;
import com.devconnect.dto.SnippetDraft;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.ValidationException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.DatabaseInitializer;
import com.devconnect.infra.JdbcTransactionManager;
import com.devconnect.repository.sqlite.SqliteArticleRepository;
import com.devconnect.repository.sqlite.SqliteArticleVersionRepository;
import com.devconnect.repository.sqlite.SqliteCategoryRepository;
import com.devconnect.repository.sqlite.SqliteContributorRepository;
import com.devconnect.repository.sqlite.SqliteTagRepository;
import com.devconnect.repository.sqlite.SqliteUserRepository;
import com.devconnect.repository.sqlite.SqliteEncounterRepository;
import com.devconnect.repository.sqlite.SqliteRatingRepository;
import com.devconnect.repository.sqlite.SqliteVerificationRepository;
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

class EditTransactionIT {

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private ArticleService articleService;
    private SqliteUserRepository users;
    private User developer;
    private User reviewer;
    private User admin;
    private Category sql;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("edit-transaction-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        users = new SqliteUserRepository(connectionProvider);
        SqliteCategoryRepository categories = new SqliteCategoryRepository(connectionProvider);
        SqliteTagRepository tags = new SqliteTagRepository(connectionProvider);
        SqliteArticleRepository articles = new SqliteArticleRepository(connectionProvider);
        SqliteArticleVersionRepository articleVersions = new SqliteArticleVersionRepository(connectionProvider);
        SqliteContributorRepository contributors = new SqliteContributorRepository(connectionProvider, Clock.systemUTC());
        JdbcTransactionManager transactionManager = new JdbcTransactionManager(connectionProvider);
        articleService = new ArticleService(
                new AccessPolicy(),
                new ArticleValidator(categories),
                articles,
                tags,
                categories,
                articleVersions,
                new SqliteVerificationRepository(connectionProvider),
                new SqliteRatingRepository(connectionProvider),
                new SqliteEncounterRepository(connectionProvider),
                transactionManager,
                new ArticleRevisionWriter(articles, articleVersions, contributors, transactionManager, Clock.systemUTC()), Clock.systemUTC());
        developer = users.save(unsavedUser("alice", Role.DEVELOPER));
        reviewer = users.save(unsavedUser("rita", Role.REVIEWER));
        admin = users.save(unsavedUser("ada", Role.ADMIN));
        sql = categories.findByName("SQL").orElseThrow();
    }

    @AfterEach
    void tearDown() {
        connectionProvider.close();
    }

    @Test
    void verifiedArticleEditWritesHistoryResetsStatusAndLeavesRelatedRowsIntact() throws SQLException {
        Article saved = createVerifiedArticle();
        ArticleEdit edit = editedTitle("Edited nightly deadlock");

        Article updated = articleService.editArticle(reviewer, saved.id(), edit, "Clarified after review");

        assertEquals(2, updated.currentVersion());
        assertEquals(VerificationStatus.UNVERIFIED, updated.status());
        assertEquals("Edited nightly deadlock", updated.title());
        assertEquals(developer.id(), updated.author().id());
        assertEquals(1, count("article_versions"));
        assertEquals(1, storedVersionNumber(saved.id()));
        String snapshot = storedSnapshot(saved.id());
        assertTrue(snapshot.contains("Nightly batch deadlock"));
        assertTrue(snapshot.contains("Two updates wait on each other."));
        assertTrue(snapshot.contains("Lock tables in a fixed order"));
        assertTrue(snapshot.contains("LOCK TABLE parent;"));
        assertEquals(reviewer.id(), storedEditorId(saved.id()));
        assertEquals("Clarified after review", storedChangeNote(saved.id()));
        assertEquals("Edited nightly deadlock", storedArticleTitle(saved.id()));
        assertEquals(2, storedArticleVersion(saved.id()));
        assertEquals("UNVERIFIED", storedArticleStatus(saved.id()));
        assertEquals(developer.id(), storedAuthorId(saved.id()));
        assertEquals(sql.id(), storedCategoryId(saved.id()));
        assertEquals(saved.createdAt().toString(), storedCreatedAt(saved.id()));
        assertEquals(1, count("solutions"));
        assertEquals(2, count("code_snippets"));
        assertEquals(1, count("article_tags"));
        assertEquals(1, count("verifications"));
        assertEquals("Reproduced the fix.", storedVerificationNote(saved.id()));
        assertEquals(1, count("article_contributors"));
        assertEquals(1, contributorCountFor(saved.id(), reviewer.id()));
        assertTrue(updated.contributors().contains(reviewer));
    }

    @Test
    void conflictingHistoryRowRollsBackTheArticleAndLeavesContributorsUnchanged() throws SQLException {
        Article saved = createVerifiedArticle();
        insertConflictingHistory(saved.id());
        String originalTitle = storedArticleTitle(saved.id());
        String originalStatus = storedArticleStatus(saved.id());
        int originalVersion = storedArticleVersion(saved.id());
        String originalUpdatedAt = storedUpdatedAt(saved.id());

        assertThrows(
                DataAccessException.class,
                () -> articleService.editArticle(
                        reviewer, saved.id(), editedTitle("Should roll back"), "Conflict"));

        assertEquals(originalTitle, storedArticleTitle(saved.id()));
        assertEquals(originalStatus, storedArticleStatus(saved.id()));
        assertEquals(originalVersion, storedArticleVersion(saved.id()));
        assertEquals(originalUpdatedAt, storedUpdatedAt(saved.id()));
        assertEquals(1, count("article_versions"));
        assertEquals("preinserted snapshot", storedSnapshot(saved.id()));
        assertEquals(0, count("article_contributors"));
    }

    @Test
    void failedArticleUpdateRollsBackTheAlreadyInsertedHistoryRow() throws SQLException {
        Article saved = createVerifiedArticle();
        failArticleUpdates();

        assertThrows(
                DataAccessException.class,
                () -> articleService.editArticle(
                        reviewer, saved.id(), editedTitle("Should roll back"), "Forced failure"));

        assertEquals(0, count("article_versions"));
        assertEquals("Nightly batch deadlock", storedArticleTitle(saved.id()));
        assertEquals("VERIFIED", storedArticleStatus(saved.id()));
        assertEquals(1, storedArticleVersion(saved.id()));
        assertEquals(0, count("article_contributors"));
    }

    @Test
    void unchangedEditAgainstSqliteCreatesNoHistoryAndKeepsVerifiedStatus() throws SQLException {
        Article saved = createVerifiedArticle();
        ArticleEdit unchanged = new ArticleEdit(
                saved.title(),
                saved.problemDescription(),
                saved.environment(),
                saved.rootCause(),
                saved.troubleshootingSteps());

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> articleService.editArticle(developer, saved.id(), unchanged, "No real change"));

        assertEquals("No changes to save", exception.getMessage());
        assertEquals(0, count("article_versions"));
        assertEquals("VERIFIED", storedArticleStatus(saved.id()));
        assertEquals(1, storedArticleVersion(saved.id()));
    }

    @Test
    void adminCannotEditAnArticleAgainstSqlite() throws SQLException {
        Article saved = createVerifiedArticle();

        AuthorizationException exception = assertThrows(
                AuthorizationException.class,
                () -> articleService.editArticle(
                        admin, saved.id(), editedTitle("Admin rewrite"), "Should be refused"));

        assertEquals(AccessPolicy.AUTHOR_PERMISSION_REQUIRED, exception.getMessage());
        assertEquals(0, count("article_versions"));
        assertEquals("VERIFIED", storedArticleStatus(saved.id()));
        assertEquals("Nightly batch deadlock", storedArticleTitle(saved.id()));
    }

    @Test
    void nonAuthorEditingTwiceKeepsOneContributorRowAndTheOriginalTimestamp() throws SQLException {
        Article saved = createVerifiedArticle();

        articleService.editArticle(reviewer, saved.id(), editedTitle("First reviewer rewrite"), "First clarification");
        String firstContributedAt = storedFirstContributedAt(saved.id(), reviewer.id());
        articleService.editArticle(
                reviewer, saved.id(), editedTitle("Second reviewer rewrite"), "Second clarification");
        ArticleDetails details = articleService.getArticleDetails(developer, saved.id());

        assertEquals(1, count("article_contributors"));
        assertEquals(1, contributorCountFor(saved.id(), reviewer.id()));
        assertEquals(firstContributedAt, storedFirstContributedAt(saved.id(), reviewer.id()));
        assertEquals(developer.id(), storedAuthorId(saved.id()));
        assertEquals(List.of(reviewer.fullName()), details.contributorNames());
    }

    @Test
    void authorEditingOwnArticleLeavesContributorsEmpty() throws SQLException {
        Article saved = createVerifiedArticle();

        articleService.editArticle(developer, saved.id(), editedTitle("Author rewrite"), "Author clarification");
        ArticleDetails details = articleService.getArticleDetails(developer, saved.id());

        assertEquals(0, count("article_contributors"));
        assertEquals(developer.id(), storedAuthorId(saved.id()));
        assertTrue(details.contributorNames().isEmpty());
    }

    @Test
    void failedContributorInsertRollsBackTheWholeEdit() throws SQLException {
        Article saved = createVerifiedArticle();
        String originalTitle = storedArticleTitle(saved.id());
        String originalStatus = storedArticleStatus(saved.id());
        int originalVersion = storedArticleVersion(saved.id());
        String originalUpdatedAt = storedUpdatedAt(saved.id());
        failContributorInserts();

        assertThrows(
                DataAccessException.class,
                () -> articleService.editArticle(
                        reviewer, saved.id(), editedTitle("Should roll back"), "Contributor failure"));

        assertEquals(0, count("article_versions"));
        assertEquals(originalTitle, storedArticleTitle(saved.id()));
        assertEquals(originalStatus, storedArticleStatus(saved.id()));
        assertEquals(originalVersion, storedArticleVersion(saved.id()));
        assertEquals(originalUpdatedAt, storedUpdatedAt(saved.id()));
        assertEquals(0, count("article_contributors"));
    }

    @Test
    void multipleContributorsDisplayInFirstContributedAtOrder() throws SQLException {
        Article saved = createVerifiedArticle();
        User earlierEditorWithHigherId = users.save(unsavedUser("sam", Role.DEVELOPER));

        articleService.editArticle(
                earlierEditorWithHigherId,
                saved.id(),
                editedTitle("Higher id editor rewrite"),
                "First contribution");
        stampContributorTime(saved.id(), earlierEditorWithHigherId.id(), "2026-12-22T10:00");
        articleService.editArticle(
                reviewer, saved.id(), editedTitle("Lower id editor rewrite"), "Second contribution");
        stampContributorTime(saved.id(), reviewer.id(), "2026-12-22T11:00");
        ArticleDetails details = articleService.getArticleDetails(developer, saved.id());

        assertTrue(earlierEditorWithHigherId.id() > reviewer.id());
        assertEquals(
                List.of(earlierEditorWithHigherId.fullName(), reviewer.fullName()),
                details.contributorNames());
    }

    private Article createVerifiedArticle() throws SQLException {
        Article saved = articleService.createArticle(
                developer,
                ArticleCreationFixtures.completeDraft(
                        sql.id(),
                        List.of("locking"),
                        List.of(ArticleCreationFixtures.solutionWithSnippets(
                                ArticleCreationFixtures.snippet("SQL", "LOCK TABLE parent;"),
                                new SnippetDraft("SQL", "LOCK TABLE child;", "Then lock the child.")))));
        markVerified(saved.id());
        insertVerification(saved.id());
        return articleService.getArticleDetails(developer, saved.id()).article();
    }

    private void markVerified(int articleId) throws SQLException {
        try (PreparedStatement statement = connectionProvider
                .connection()
                .prepareStatement("UPDATE articles SET verification_status = 'VERIFIED' WHERE id = ?")) {
            statement.setInt(1, articleId);
            statement.executeUpdate();
        }
    }

    private void insertVerification(int articleId) throws SQLException {
        try (PreparedStatement statement = connectionProvider.connection().prepareStatement("""
                INSERT INTO verifications (article_id, status, reviewer_id, note, reviewed_at)
                VALUES (?, 'VERIFIED', ?, 'Reproduced the fix.', '2026-12-22T14:00')
                """)) {
            statement.setInt(1, articleId);
            statement.setInt(2, reviewer.id());
            statement.executeUpdate();
        }
    }

    private void insertConflictingHistory(int articleId) throws SQLException {
        try (PreparedStatement statement = connectionProvider.connection().prepareStatement("""
                INSERT INTO article_versions (
                  article_id, version_number, snapshot, change_note, editor_id, saved_at)
                VALUES (?, 1, 'preinserted snapshot', 'conflict', ?, '2026-12-22T09:15')
                """)) {
            statement.setInt(1, articleId);
            statement.setInt(2, reviewer.id());
            statement.executeUpdate();
        }
    }

    private void failArticleUpdates() throws SQLException {
        try (Statement statement = connectionProvider.connection().createStatement()) {
            statement.execute("""
                    CREATE TRIGGER fail_article_update
                    BEFORE UPDATE ON articles
                    BEGIN
                      SELECT RAISE(ABORT, 'forced article update failure');
                    END
                    """);
        }
    }

    private void failContributorInserts() throws SQLException {
        try (Statement statement = connectionProvider.connection().createStatement()) {
            statement.execute("""
                    CREATE TRIGGER fail_contributor_insert
                    BEFORE INSERT ON article_contributors
                    BEGIN
                      SELECT RAISE(ABORT, 'forced contributor failure');
                    END
                    """);
        }
    }

    private void stampContributorTime(int articleId, int userId, String contributedAt) throws SQLException {
        try (PreparedStatement statement = connectionProvider.connection().prepareStatement("""
                UPDATE article_contributors
                SET first_contributed_at = ?
                WHERE article_id = ? AND user_id = ?
                """)) {
            statement.setString(1, contributedAt);
            statement.setInt(2, articleId);
            statement.setInt(3, userId);
            statement.executeUpdate();
        }
    }

    private static ArticleEdit editedTitle(String title) {
        return new ArticleEdit(
                title,
                "Two updates wait on each other.",
                "PostgreSQL 16",
                "Lock order differs between jobs.",
                "Lock the parent row first.");
    }

    private int count(String tableName) throws SQLException {
        try (Statement statement = connectionProvider.connection().createStatement();
                ResultSet resultSet = statement.executeQuery("SELECT COUNT(*) FROM " + tableName)) {
            assertTrue(resultSet.next());
            return resultSet.getInt(1);
        }
    }

    private String storedArticleTitle(int articleId) throws SQLException {
        return storedArticleText(articleId, "title");
    }

    private String storedArticleStatus(int articleId) throws SQLException {
        return storedArticleText(articleId, "verification_status");
    }

    private String storedCreatedAt(int articleId) throws SQLException {
        return storedArticleText(articleId, "created_at");
    }

    private String storedUpdatedAt(int articleId) throws SQLException {
        return storedArticleText(articleId, "updated_at");
    }

    private int storedArticleVersion(int articleId) throws SQLException {
        return storedArticleInt(articleId, "current_version");
    }

    private int storedAuthorId(int articleId) throws SQLException {
        return storedArticleInt(articleId, "author_id");
    }

    private int storedCategoryId(int articleId) throws SQLException {
        return storedArticleInt(articleId, "category_id");
    }

    private String storedArticleText(int articleId, String column) throws SQLException {
        try (PreparedStatement statement = connectionProvider
                .connection()
                .prepareStatement("SELECT " + column + " FROM articles WHERE id = ?")) {
            statement.setInt(1, articleId);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getString(1);
            }
        }
    }

    private int storedArticleInt(int articleId, String column) throws SQLException {
        try (PreparedStatement statement = connectionProvider
                .connection()
                .prepareStatement("SELECT " + column + " FROM articles WHERE id = ?")) {
            statement.setInt(1, articleId);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getInt(1);
            }
        }
    }

    private int storedVersionNumber(int articleId) throws SQLException {
        return storedVersionInt(articleId, "version_number");
    }

    private int storedEditorId(int articleId) throws SQLException {
        return storedVersionInt(articleId, "editor_id");
    }

    private String storedSnapshot(int articleId) throws SQLException {
        return storedVersionText(articleId, "snapshot");
    }

    private String storedChangeNote(int articleId) throws SQLException {
        return storedVersionText(articleId, "change_note");
    }

    private int storedVersionInt(int articleId, String column) throws SQLException {
        try (PreparedStatement statement = connectionProvider
                .connection()
                .prepareStatement("SELECT " + column + " FROM article_versions WHERE article_id = ?")) {
            statement.setInt(1, articleId);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getInt(1);
            }
        }
    }

    private String storedVersionText(int articleId, String column) throws SQLException {
        try (PreparedStatement statement = connectionProvider
                .connection()
                .prepareStatement("SELECT " + column + " FROM article_versions WHERE article_id = ?")) {
            statement.setInt(1, articleId);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getString(1);
            }
        }
    }

    private String storedVerificationNote(int articleId) throws SQLException {
        try (PreparedStatement statement = connectionProvider
                .connection()
                .prepareStatement("SELECT note FROM verifications WHERE article_id = ?")) {
            statement.setInt(1, articleId);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getString(1);
            }
        }
    }

    private int contributorCountFor(int articleId, int userId) throws SQLException {
        try (PreparedStatement statement = connectionProvider.connection().prepareStatement("""
                SELECT COUNT(*) FROM article_contributors WHERE article_id = ? AND user_id = ?
                """)) {
            statement.setInt(1, articleId);
            statement.setInt(2, userId);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getInt(1);
            }
        }
    }

    private String storedFirstContributedAt(int articleId, int userId) throws SQLException {
        try (PreparedStatement statement = connectionProvider.connection().prepareStatement("""
                SELECT first_contributed_at FROM article_contributors WHERE article_id = ? AND user_id = ?
                """)) {
            statement.setInt(1, articleId);
            statement.setInt(2, userId);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getString(1);
            }
        }
    }

    private static User unsavedUser(String username, Role role) {
        return new User(
                0,
                username + " Example",
                username,
                username + "@devconnect.local",
                "stored-hash-" + username,
                role,
                true);
    }
}
