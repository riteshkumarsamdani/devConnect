package com.devconnect.service;

import java.time.Clock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.Category;
import com.devconnect.domain.Role;
import com.devconnect.domain.Tag;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ArticleDraft;
import com.devconnect.dto.SnippetDraft;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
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

class CreateArticleIT {

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private ArticleService articleService;
    private SqliteTagRepository tags;
    private User developer;
    private User admin;
    private Category sql;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("create-article-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        SqliteUserRepository users = new SqliteUserRepository(connectionProvider);
        SqliteCategoryRepository categories = new SqliteCategoryRepository(connectionProvider);
        tags = new SqliteTagRepository(connectionProvider);
        SqliteArticleRepository articles = new SqliteArticleRepository(connectionProvider);
        SqliteArticleVersionRepository articleVersions = new SqliteArticleVersionRepository(connectionProvider);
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
                new ArticleRevisionWriter(
                        articles,
                        articleVersions,
                        new SqliteContributorRepository(connectionProvider, Clock.systemUTC()),
                        transactionManager, Clock.systemUTC()), Clock.systemUTC());
        developer = users.save(unsavedUser("alice", Role.DEVELOPER));
        admin = users.save(unsavedUser("ada", Role.ADMIN));
        sql = categories.findByName("SQL").orElseThrow();
    }

    @AfterEach
    void tearDown() {
        connectionProvider.close();
    }

    @Test
    void completeAggregateIsPersistedWithSolutionsAndSnippets() throws SQLException {
        ArticleDraft draft = ArticleCreationFixtures.completeDraft(
                sql.id(),
                List.of("locking"),
                List.of(ArticleCreationFixtures.solutionWithSnippets(
                        ArticleCreationFixtures.snippet("SQL", "LOCK TABLE parent;"),
                        new SnippetDraft("SQL", "LOCK TABLE child;", "Then lock the child."))));

        Article saved = articleService.createArticle(developer, draft);

        assertEquals(1, saved.id());
        assertEquals(VerificationStatus.UNVERIFIED, saved.status());
        assertEquals(1, saved.currentVersion());
        assertEquals(developer.id(), saved.author().id());
        assertEquals(1, saved.solutions().size());
        assertEquals(2, saved.solutions().getFirst().snippets().size());
        assertEquals(1, count("articles"));
        assertEquals(1, count("solutions"));
        assertEquals(2, count("code_snippets"));
        assertEquals(1, count("article_tags"));
        assertEquals("locking", saved.tags().getFirst().name());
    }

    @Test
    void existingTagIsReusedWithoutChangingSpelling() throws SQLException {
        Tag existing = tags.findOrCreate("deadlock");
        ArticleDraft draft = ArticleCreationFixtures.completeDraft(
                sql.id(),
                List.of(" Deadlock "),
                List.of(ArticleCreationFixtures.solutionWithoutSnippets()));

        Article saved = articleService.createArticle(developer, draft);

        assertEquals(existing.id(), saved.tags().getFirst().id());
        assertEquals("deadlock", saved.tags().getFirst().name());
        assertEquals(1, count("tags"));
        assertEquals("deadlock", storedTagName(existing.id()));
    }

    @Test
    void newTagIsCreatedAndLinked() throws SQLException {
        ArticleDraft draft = ArticleCreationFixtures.completeDraft(
                sql.id(),
                List.of("cmake"),
                List.of(ArticleCreationFixtures.solutionWithoutSnippets()));

        Article saved = articleService.createArticle(developer, draft);

        assertEquals(1, saved.tags().size());
        assertEquals("cmake", saved.tags().getFirst().name());
        assertEquals(1, count("tags"));
        assertEquals(1, count("article_tags"));
    }

    @Test
    void snippetInsertFailureRollsBackArticleSolutionsAndTags() throws SQLException {
        failSnippetInserts();
        ArticleDraft draft = ArticleCreationFixtures.completeDraft(
                sql.id(),
                List.of("rollback-tag"),
                List.of(ArticleCreationFixtures.solutionWithSnippets(
                        ArticleCreationFixtures.snippet("SQL", "LOCK TABLE parent;"))));

        assertThrows(DataAccessException.class, () -> articleService.createArticle(developer, draft));

        assertEquals(0, count("articles"));
        assertEquals(0, count("solutions"));
        assertEquals(0, count("code_snippets"));
        assertEquals(0, count("article_tags"));
        assertEquals(0, count("tags"));
    }

    @Test
    void adminCannotCreateAnArticle() throws SQLException {
        AuthorizationException exception = assertThrows(
                AuthorizationException.class,
                () -> articleService.createArticle(admin, ArticleCreationFixtures.completeDraft(sql.id())));

        assertEquals(AccessPolicy.AUTHOR_PERMISSION_REQUIRED, exception.getMessage());
        assertEquals(0, count("articles"));
    }

    private void failSnippetInserts() throws SQLException {
        try (Statement statement = connectionProvider.connection().createStatement()) {
            statement.execute("""
                    CREATE TRIGGER fail_snippet_insert
                    BEFORE INSERT ON code_snippets
                    BEGIN
                      SELECT RAISE(ABORT, 'forced snippet failure');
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
