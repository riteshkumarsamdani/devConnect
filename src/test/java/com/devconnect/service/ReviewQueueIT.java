package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.Category;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.dto.ArticleDraft;
import com.devconnect.dto.ArticleEdit;
import com.devconnect.dto.ReviewQueueItem;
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
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ReviewQueueIT {

    private static final LocalDateTime EARLIER = LocalDateTime.of(2026, 12, 21, 10, 0);
    private static final LocalDateTime LATER = LocalDateTime.of(2026, 12, 22, 11, 30);

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private ArticleService articleService;
    private VerificationService verificationService;
    private User developer;
    private User reviewer;
    private User admin;
    private Category sql;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("review-queue-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        SqliteUserRepository users = new SqliteUserRepository(connectionProvider);
        SqliteCategoryRepository categories = new SqliteCategoryRepository(connectionProvider);
        SqliteTagRepository tags = new SqliteTagRepository(connectionProvider);
        SqliteArticleRepository articles = new SqliteArticleRepository(connectionProvider);
        SqliteArticleVersionRepository articleVersions = new SqliteArticleVersionRepository(connectionProvider);
        SqliteContributorRepository contributors = new SqliteContributorRepository(connectionProvider, Clock.systemUTC());
        JdbcTransactionManager transactionManager = new JdbcTransactionManager(connectionProvider);
        AccessPolicy accessPolicy = new AccessPolicy();
        articleService = new ArticleService(
                accessPolicy,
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
        verificationService = new VerificationService(
                accessPolicy,
                articles,
                new SqliteVerificationRepository(connectionProvider),
                transactionManager, Clock.systemUTC());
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
    void reviewerQueueListsDeveloperArticlesOldestFirstAndOmitsVerifiedArticles() throws SQLException {
        Article later = articleService.createArticle(developer, namedDraft("Later deadlock"));
        Article earlier = articleService.createArticle(developer, namedDraft("Earlier deadlock"));
        Article verified = articleService.createArticle(reviewer, namedDraft("Reviewer verified article"));
        stampUpdatedAt(later.id(), LATER);
        stampUpdatedAt(earlier.id(), EARLIER);
        stampUpdatedAt(verified.id(), EARLIER);
        markVerified(verified.id());

        List<ReviewQueueItem> queue = verificationService.getUnverifiedQueue(reviewer);

        assertEquals(2, queue.size());
        assertEquals(
                new ReviewQueueItem(
                        earlier.id(), "Earlier deadlock", "SQL", developer.fullName(), 1, EARLIER),
                queue.getFirst());
        assertEquals(
                new ReviewQueueItem(later.id(), "Later deadlock", "SQL", developer.fullName(), 1, LATER),
                queue.get(1));
        assertTrue(queue.stream().noneMatch(item -> item.id() == verified.id()));
    }

    @Test
    void reviewerOwnUnverifiedArticleIsOmittedFromTheQueue() {
        Article own = articleService.createArticle(reviewer, namedDraft("Reviewer own unverified"));
        Article other = articleService.createArticle(developer, namedDraft("Developer unverified"));

        List<ReviewQueueItem> queue = verificationService.getUnverifiedQueue(reviewer);

        assertEquals(1, queue.size());
        assertEquals(other.id(), queue.getFirst().id());
        assertTrue(queue.stream().noneMatch(item -> item.id() == own.id()));
    }

    @Test
    void editingTheOlderDeveloperArticleShowsVersionTwoOnTheQueue() throws SQLException {
        Article later = articleService.createArticle(developer, namedDraft("Later deadlock"));
        Article earlier = articleService.createArticle(developer, namedDraft("Earlier deadlock"));
        stampUpdatedAt(later.id(), LATER);
        stampUpdatedAt(earlier.id(), EARLIER);

        Article edited = articleService.editArticle(
                developer, earlier.id(), editedTitle("Earlier deadlock revised"), "Clarified the lock order");
        List<ReviewQueueItem> queue = verificationService.getUnverifiedQueue(reviewer);

        ReviewQueueItem editedItem = queue.stream()
                .filter(item -> item.id() == earlier.id())
                .findFirst()
                .orElseThrow();
        assertEquals(2, edited.currentVersion());
        assertEquals(2, editedItem.version());
        assertEquals("Earlier deadlock revised", editedItem.title());
        assertEquals(edited.updatedAt(), editedItem.updatedAt());
        assertEquals(later.id(), queue.getFirst().id());
        assertEquals(earlier.id(), queue.get(1).id());
    }

    @Test
    void queueIsEmptyWhenEveryArticleIsVerified() throws SQLException {
        Article first = articleService.createArticle(developer, namedDraft("First deadlock"));
        Article second = articleService.createArticle(developer, namedDraft("Second deadlock"));
        markVerified(first.id());
        markVerified(second.id());

        assertTrue(verificationService.getUnverifiedQueue(reviewer).isEmpty());
    }

    @Test
    void developerCannotLoadTheReviewQueue() {
        AuthorizationException exception = assertThrows(
                AuthorizationException.class, () -> verificationService.getUnverifiedQueue(developer));

        assertEquals(AccessPolicy.REVIEWER_PERMISSION_REQUIRED, exception.getMessage());
    }

    @Test
    void adminCannotLoadTheReviewQueue() {
        AuthorizationException exception = assertThrows(
                AuthorizationException.class, () -> verificationService.getUnverifiedQueue(admin));

        assertEquals(AccessPolicy.REVIEWER_PERMISSION_REQUIRED, exception.getMessage());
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

    private void stampUpdatedAt(int articleId, LocalDateTime updatedAt) throws SQLException {
        try (PreparedStatement statement = connectionProvider
                .connection()
                .prepareStatement("UPDATE articles SET updated_at = ? WHERE id = ?")) {
            statement.setString(1, updatedAt.toString());
            statement.setInt(2, articleId);
            statement.executeUpdate();
        }
    }

    private void markVerified(int articleId) throws SQLException {
        try (PreparedStatement statement = connectionProvider
                .connection()
                .prepareStatement("UPDATE articles SET verification_status = ? WHERE id = ?")) {
            statement.setString(1, "VERIFIED");
            statement.setInt(2, articleId);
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
