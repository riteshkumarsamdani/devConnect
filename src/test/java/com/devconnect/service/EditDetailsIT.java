package com.devconnect.service;

import java.time.Clock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.Category;
import com.devconnect.domain.Role;
import com.devconnect.domain.Tag;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.SnippetDraft;
import com.devconnect.dto.SolutionDraft;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.NotFoundException;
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

class EditDetailsIT {

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private ArticleService articleService;
    private SqliteArticleRepository articles;
    private SqliteUserRepository users;
    private User developer;
    private User reviewer;
    private User admin;
    private Category sql;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("edit-details-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        users = new SqliteUserRepository(connectionProvider);
        SqliteCategoryRepository categories = new SqliteCategoryRepository(connectionProvider);
        SqliteTagRepository tags = new SqliteTagRepository(connectionProvider);
        articles = new SqliteArticleRepository(connectionProvider);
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
    void addSolutionWritesSnapshotWithOldSolutionsIncrementsVersionResetsStatusAndRecordsContributor()
            throws SQLException {
        Article saved = createVerifiedArticle();

        Article updated = articleService.addSolution(
                reviewer,
                saved.id(),
                new SolutionDraft("Retry with backoff", "Wait and retry the transaction.", List.of()),
                "Added a retry strategy");

        assertEquals(2, updated.currentVersion());
        assertEquals(VerificationStatus.UNVERIFIED, updated.status());
        assertEquals(2, updated.solutions().size());
        assertEquals(1, count("article_versions"));
        assertEquals(2, storedArticleVersion(saved.id()));
        assertEquals("UNVERIFIED", storedArticleStatus(saved.id()));
        assertTrue(storedSnapshot(saved.id()).contains("Lock tables in a fixed order"));
        assertEquals(1, contributorCountFor(saved.id(), reviewer.id()));
    }

    @Test
    void addSnippetWritesSnapshotIncrementsVersionResetsStatusAndRecordsContributor() throws SQLException {
        Article saved = createVerifiedArticle();
        int solutionId = saved.solutions().getFirst().id();

        Article updated = articleService.addSnippet(
                reviewer,
                saved.id(),
                solutionId,
                new SnippetDraft("SQL", "SET lock_timeout = '5s';", "Fail faster."),
                "Added a timeout snippet");

        assertEquals(2, updated.currentVersion());
        assertEquals(VerificationStatus.UNVERIFIED, updated.status());
        assertEquals(3, updated.solutions().getFirst().snippets().size());
        assertEquals(1, count("article_versions"));
        assertTrue(storedSnapshot(saved.id()).contains("LOCK TABLE parent;"));
        assertEquals("UNVERIFIED", storedArticleStatus(saved.id()));
        assertEquals(1, contributorCountFor(saved.id(), reviewer.id()));
    }

    @Test
    void editSolutionUpdatesSolutionTextWritesSnapshotIncrementsVersionAndResetsStatus() throws SQLException {
        Article saved = createVerifiedArticle();
        int solutionId = saved.solutions().getFirst().id();

        Article updated = articleService.editSolution(
                developer,
                saved.id(),
                solutionId,
                "Use a single lock order",
                "Always lock parent, then child.",
                "Clarified the lock order");

        assertEquals(2, updated.currentVersion());
        assertEquals(VerificationStatus.UNVERIFIED, updated.status());
        assertEquals("Use a single lock order", updated.solutions().getFirst().title());
        assertEquals("Always lock parent, then child.", updated.solutions().getFirst().explanation());
        assertEquals(2, updated.solutions().getFirst().snippets().size());
        assertEquals(1, count("article_versions"));
        assertTrue(storedSnapshot(saved.id()).contains("Lock tables in a fixed order"));
        assertEquals("UNVERIFIED", storedArticleStatus(saved.id()));
    }

    @Test
    void addTagsLinksNormalizedNewTagsDeduplicatesExistingIncrementsVersionAndResetsStatus() throws SQLException {
        Article saved = createVerifiedArticle();

        Article updated = articleService.addTags(
                reviewer, saved.id(), List.of(" Locking ", "postgres", "POSTGRES"), "Added postgres tag");

        assertEquals(2, updated.currentVersion());
        assertEquals(VerificationStatus.UNVERIFIED, updated.status());
        assertEquals(List.of("locking", "postgres"), updated.tags().stream().map(Tag::name).toList());
        assertEquals(1, count("article_versions"));
        assertEquals(2, count("article_tags"));
        assertEquals("UNVERIFIED", storedArticleStatus(saved.id()));
        assertEquals(1, contributorCountFor(saved.id(), reviewer.id()));
    }

    @Test
    void crossArticleSolutionIdIsRejectedForAddSnippetAndEditSolution() throws SQLException {
        Article first = createVerifiedArticle();
        Article second = articleService.createArticle(
                developer,
                ArticleCreationFixtures.completeDraft(
                        sql.id(), List.of("timeout"), List.of(ArticleCreationFixtures.solutionWithoutSnippets())));
        int foreignSolutionId = second.solutions().getFirst().id();

        NotFoundException snippetFailure = assertThrows(
                NotFoundException.class,
                () -> articleService.addSnippet(
                        developer,
                        first.id(),
                        foreignSolutionId,
                        new SnippetDraft("SQL", "SELECT 1;", ""),
                        "Note"));
        NotFoundException editFailure = assertThrows(
                NotFoundException.class,
                () -> articleService.editSolution(
                        developer, first.id(), foreignSolutionId, "New title", "New explanation", "Note"));

        assertEquals("Solution " + foreignSolutionId + " was not found.", snippetFailure.getMessage());
        assertEquals("Solution " + foreignSolutionId + " was not found.", editFailure.getMessage());
        assertEquals(0, count("article_versions"));
        assertEquals(1, storedArticleVersion(first.id()));
        assertEquals("VERIFIED", storedArticleStatus(first.id()));
    }

    @Test
    void failedAddSolutionRollsBackSnapshotAndVersionUpdate() throws SQLException {
        Article saved = createVerifiedArticle();
        failSolutionInserts();

        assertThrows(
                DataAccessException.class,
                () -> articleService.addSolution(
                        reviewer,
                        saved.id(),
                        new SolutionDraft("Retry with backoff", "Wait and retry.", List.of()),
                        "Should roll back"));

        assertEquals(0, count("article_versions"));
        assertEquals(1, storedArticleVersion(saved.id()));
        assertEquals("VERIFIED", storedArticleStatus(saved.id()));
        assertEquals(1, count("solutions"));
        assertEquals(0, count("article_contributors"));
    }

    @Test
    void failedAddTagRollsBackSnapshotVersionUpdateAndTagCreation() throws SQLException {
        Article saved = createVerifiedArticle();
        failArticleTagInserts();

        assertThrows(
                DataAccessException.class,
                () -> articleService.addTags(reviewer, saved.id(), List.of("postgres"), "Should roll back"));

        assertEquals(0, count("article_versions"));
        assertEquals(1, storedArticleVersion(saved.id()));
        assertEquals("VERIFIED", storedArticleStatus(saved.id()));
        assertEquals(1, count("article_tags"));
        assertFalse(tagExists("postgres"));
        assertEquals(0, count("article_contributors"));
    }

    @Test
    void adminCannotAddSolutionSnippetEditSolutionOrAddTagsAgainstSqlite() throws SQLException {
        Article saved = createVerifiedArticle();
        int solutionId = saved.solutions().getFirst().id();

        AuthorizationException addSolutionFailure = assertThrows(
                AuthorizationException.class,
                () -> articleService.addSolution(
                        admin,
                        saved.id(),
                        new SolutionDraft("Retry", "Wait and retry.", List.of()),
                        "Should be refused"));
        AuthorizationException addSnippetFailure = assertThrows(
                AuthorizationException.class,
                () -> articleService.addSnippet(
                        admin, saved.id(), solutionId, new SnippetDraft("SQL", "SELECT 1;", ""), "Should be refused"));
        AuthorizationException editSolutionFailure = assertThrows(
                AuthorizationException.class,
                () -> articleService.editSolution(
                        admin, saved.id(), solutionId, "Title", "Explanation", "Should be refused"));
        AuthorizationException addTagsFailure = assertThrows(
                AuthorizationException.class,
                () -> articleService.addTags(admin, saved.id(), List.of("postgres"), "Should be refused"));

        assertEquals(AccessPolicy.AUTHOR_PERMISSION_REQUIRED, addSolutionFailure.getMessage());
        assertEquals(AccessPolicy.AUTHOR_PERMISSION_REQUIRED, addSnippetFailure.getMessage());
        assertEquals(AccessPolicy.AUTHOR_PERMISSION_REQUIRED, editSolutionFailure.getMessage());
        assertEquals(AccessPolicy.AUTHOR_PERMISSION_REQUIRED, addTagsFailure.getMessage());
        assertEquals(0, count("article_versions"));
        assertEquals("VERIFIED", storedArticleStatus(saved.id()));
        assertEquals(1, storedArticleVersion(saved.id()));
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

    private void failSolutionInserts() throws SQLException {
        try (Statement statement = connectionProvider.connection().createStatement()) {
            statement.execute("""
                    CREATE TRIGGER fail_solution_insert
                    BEFORE INSERT ON solutions
                    BEGIN
                      SELECT RAISE(ABORT, 'forced solution insert failure');
                    END
                    """);
        }
    }

    private void failArticleTagInserts() throws SQLException {
        try (Statement statement = connectionProvider.connection().createStatement()) {
            statement.execute("""
                    CREATE TRIGGER fail_article_tag_insert
                    BEFORE INSERT ON article_tags
                    BEGIN
                      SELECT RAISE(ABORT, 'forced article tag insert failure');
                    END
                    """);
        }
    }

    private int count(String tableName) throws SQLException {
        try (Statement statement = connectionProvider.connection().createStatement();
                ResultSet resultSet = statement.executeQuery("SELECT COUNT(*) FROM " + tableName)) {
            assertTrue(resultSet.next());
            return resultSet.getInt(1);
        }
    }

    private boolean tagExists(String tagName) throws SQLException {
        try (PreparedStatement statement = connectionProvider
                .connection()
                .prepareStatement("SELECT COUNT(*) FROM tags WHERE name = ?")) {
            statement.setString(1, tagName);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getInt(1) > 0;
            }
        }
    }

    private String storedArticleStatus(int articleId) throws SQLException {
        return storedArticleText(articleId, "verification_status");
    }

    private int storedArticleVersion(int articleId) throws SQLException {
        try (PreparedStatement statement = connectionProvider
                .connection()
                .prepareStatement("SELECT current_version FROM articles WHERE id = ?")) {
            statement.setInt(1, articleId);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getInt(1);
            }
        }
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

    private String storedSnapshot(int articleId) throws SQLException {
        try (PreparedStatement statement = connectionProvider
                .connection()
                .prepareStatement("SELECT snapshot FROM article_versions WHERE article_id = ?")) {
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
