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
import com.devconnect.dto.ArticleDraft;
import com.devconnect.dto.ArticleEdit;
import com.devconnect.dto.AuthoredArticleItem;
import com.devconnect.exception.AuthorizationException;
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
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MyArticlesIT {

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private ArticleService articleService;
    private VerificationService verificationService;
    private User admin;
    private User rita;
    private User alice;
    private User bob;
    private Category sql;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("my-articles-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        SqliteUserRepository users = new SqliteUserRepository(connectionProvider);
        SqliteCategoryRepository categories = new SqliteCategoryRepository(connectionProvider);
        SqliteTagRepository tags = new SqliteTagRepository(connectionProvider);
        SqliteArticleRepository articles = new SqliteArticleRepository(connectionProvider);
        SqliteArticleVersionRepository articleVersions = new SqliteArticleVersionRepository(connectionProvider);
        SqliteContributorRepository contributors = new SqliteContributorRepository(connectionProvider, Clock.systemUTC());
        SqliteVerificationRepository verifications = new SqliteVerificationRepository(connectionProvider);
        JdbcTransactionManager transactionManager = new JdbcTransactionManager(connectionProvider);
        AccessPolicy accessPolicy = new AccessPolicy();
        articleService = new ArticleService(
                accessPolicy,
                new ArticleValidator(categories),
                articles,
                tags,
                categories,
                articleVersions,
                verifications,
                new SqliteRatingRepository(connectionProvider),
                new SqliteEncounterRepository(connectionProvider),
                transactionManager,
                new ArticleRevisionWriter(articles, articleVersions, contributors, transactionManager, Clock.systemUTC()), Clock.systemUTC());
        verificationService = new VerificationService(
                accessPolicy, articles, verifications, transactionManager, Clock.systemUTC());
        admin = users.save(unsavedUser("Ada Admin", "admin", "admin@devconnect.local", Role.ADMIN));
        rita = users.save(unsavedUser("Rita Reviewer", "rita", "rita@devconnect.local", Role.REVIEWER));
        alice = users.save(unsavedUser("Alice Dev", "alice", "alice@devconnect.local", Role.DEVELOPER));
        bob = users.save(unsavedUser("Bob Dev", "bob", "bob@devconnect.local", Role.DEVELOPER));
        sql = categories.findByName("SQL").orElseThrow();
    }

    @AfterEach
    void tearDown() {
        connectionProvider.close();
    }

    @Test
    void developerListsOnlyOwnArticlesWithStatusAndVersionAgainstSqlite() {
        Article first = articleService.createArticle(alice, namedDraft("Alice verified"));
        articleService.createArticle(bob, namedDraft("Bob article"));
        Article second = articleService.createArticle(alice, namedDraft("Alice edited"));
        verificationService.setStatus(rita, first.id(), VerificationStatus.VERIFIED, "Reproduced the fix.");
        articleService.editArticle(alice, second.id(), editedTitle("Alice edited v2"), "Clarified the lock order");

        List<AuthoredArticleItem> listed = articleService.listByAuthor(alice);

        assertEquals(2, listed.size());
        assertEquals(
                new AuthoredArticleItem(first.id(), "Alice verified", "SQL", VerificationStatus.VERIFIED, 1),
                listed.get(0));
        assertEquals(
                new AuthoredArticleItem(second.id(), "Alice edited v2", "SQL", VerificationStatus.UNVERIFIED, 2),
                listed.get(1));
    }

    @Test
    void contributorOnlyArticleIsExcludedAgainstSqlite() throws SQLException {
        Article bobArticle = articleService.createArticle(bob, namedDraft("Bob article"));
        articleService.editArticle(alice, bobArticle.id(), editedTitle("Bob article v2"), "Clarified the lock order");

        List<AuthoredArticleItem> aliceListed = articleService.listByAuthor(alice);
        List<AuthoredArticleItem> bobListed = articleService.listByAuthor(bob);

        assertTrue(aliceListed.isEmpty());
        assertEquals(1, bobListed.size());
        assertEquals(
                new AuthoredArticleItem(bobArticle.id(), "Bob article v2", "SQL", VerificationStatus.UNVERIFIED, 2),
                bobListed.getFirst());
        assertTrue(contributorRecorded(bobArticle.id(), alice.id()));
    }

    @Test
    void reviewerCanListOwnAuthoredArticlesAgainstSqlite() {
        Article created = articleService.createArticle(rita, namedDraft("Rita article"));

        List<AuthoredArticleItem> listed = articleService.listByAuthor(rita);

        assertEquals(1, listed.size());
        assertEquals(
                new AuthoredArticleItem(created.id(), "Rita article", "SQL", VerificationStatus.UNVERIFIED, 1),
                listed.getFirst());
    }

    @Test
    void adminCannotListByAuthorAgainstSqlite() {
        AuthorizationException exception =
                assertThrows(AuthorizationException.class, () -> articleService.listByAuthor(admin));

        assertEquals("Developer or reviewer permission is required.", exception.getMessage());
    }

    private boolean contributorRecorded(int articleId, int userId) throws SQLException {
        String sql = "SELECT 1 FROM article_contributors WHERE article_id = ? AND user_id = ?";
        try (PreparedStatement statement = connectionProvider.connection().prepareStatement(sql)) {
            statement.setInt(1, articleId);
            statement.setInt(2, userId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        }
    }

    private ArticleDraft namedDraft(String title) {
        ArticleDraft draft = ArticleCreationFixtures.completeDraft(sql.id());
        return new ArticleDraft(
                title,
                draft.categoryId(),
                draft.problemDescription(),
                draft.environment(),
                draft.rootCause(),
                draft.troubleshootingSteps(),
                draft.tags(),
                draft.solutions());
    }

    private static ArticleEdit editedTitle(String title) {
        return new ArticleEdit(
                title,
                "Two updates wait on each other.",
                "PostgreSQL 16",
                "Lock order differs between jobs.",
                "Lock the parent row first.");
    }

    private static User unsavedUser(String fullName, String username, String email, Role role) {
        return new User(0, fullName, username, email, "stored-hash-" + username, role, true);
    }
}
