package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.cli.ArticleView;
import com.devconnect.domain.Article;
import com.devconnect.domain.Category;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.domain.Verification;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ArticleDetails;
import com.devconnect.dto.ArticleDraft;
import com.devconnect.dto.ReviewQueueItem;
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
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class VerificationFlowIT {

    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final String VERIFY_NOTE = "Checked on 3.2";
    private static final String RETURN_NOTE = "Needs update on 4.0";

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private ArticleService articleService;
    private VerificationService verificationService;
    private SqliteVerificationRepository verifications;
    private User alice;
    private User rita;
    private User bob;
    private User ada;
    private Category sql;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("verification-flow-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        SqliteUserRepository users = new SqliteUserRepository(connectionProvider);
        SqliteCategoryRepository categories = new SqliteCategoryRepository(connectionProvider);
        SqliteTagRepository tags = new SqliteTagRepository(connectionProvider);
        SqliteArticleRepository articles = new SqliteArticleRepository(connectionProvider);
        SqliteArticleVersionRepository articleVersions = new SqliteArticleVersionRepository(connectionProvider);
        SqliteContributorRepository contributors = new SqliteContributorRepository(connectionProvider, Clock.systemUTC());
        verifications = new SqliteVerificationRepository(connectionProvider);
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
        verificationService = new VerificationService(accessPolicy, articles, verifications, transactionManager, Clock.systemUTC());
        alice = users.save(unsavedUser("alice", Role.DEVELOPER));
        rita = users.save(unsavedUser("rita", Role.REVIEWER));
        bob = users.save(unsavedUser("bob", Role.DEVELOPER));
        ada = users.save(unsavedUser("ada", Role.ADMIN));
        sql = categories.findByName("SQL").orElseThrow();
    }

    @AfterEach
    void tearDown() {
        connectionProvider.close();
    }

    @Test
    void reviewerVerifiesDeveloperArticleAndSecondDeveloperSeesTheDecision() throws SQLException {
        Article aliceArticle = articleService.createArticle(alice, completeDraft());
        Article ritaArticle = articleService.createArticle(rita, completeDraft());
        List<ReviewQueueItem> queueBefore = verificationService.getUnverifiedQueue(rita);
        String originalUpdatedAt = storedUpdatedAt(aliceArticle.id());
        int originalVersion = storedCurrentVersion(aliceArticle.id());

        AuthorizationException selfVerification = assertThrows(
                AuthorizationException.class,
                () -> verificationService.setStatus(
                        rita, ritaArticle.id(), VerificationStatus.VERIFIED, VERIFY_NOTE));
        Verification recorded = verificationService.setStatus(
                rita, aliceArticle.id(), VerificationStatus.VERIFIED, VERIFY_NOTE);
        List<ReviewQueueItem> queueAfter = verificationService.getUnverifiedQueue(rita);
        ArticleDetails opened = articleService.getArticleDetails(bob, aliceArticle.id());
        String rendered = new ArticleView().render(opened);

        assertTrue(queueBefore.stream().anyMatch(item -> item.id() == aliceArticle.id()));
        assertEquals(VerificationService.SELF_VERIFICATION_REFUSED, selfVerification.getMessage());
        assertEquals("UNVERIFIED", storedStatus(ritaArticle.id()));
        assertTrue(verifications.findLatest(ritaArticle.id()).isEmpty());
        assertEquals(rita, recorded.reviewer());
        assertEquals(VERIFY_NOTE, recorded.note());
        assertEquals(VerificationStatus.VERIFIED, recorded.status());
        assertTrue(queueAfter.stream().noneMatch(item -> item.id() == aliceArticle.id()));
        assertEquals("VERIFIED", storedStatus(aliceArticle.id()));
        assertEquals(0, count("article_versions"));
        assertEquals(0, count("article_contributors"));
        assertEquals(originalUpdatedAt, storedUpdatedAt(aliceArticle.id()));
        assertEquals(originalVersion, storedCurrentVersion(aliceArticle.id()));
        assertEquals(VerificationStatus.VERIFIED, opened.article().status());
        assertTrue(rendered.contains("Status: VERIFIED"));
        assertTrue(rendered.contains("Decision: VERIFIED"));
        assertTrue(rendered.contains("Reviewer: rita Example"));
        assertTrue(rendered.contains("Reviewed at: " + TIMESTAMP.format(recorded.reviewedAt())));
        assertTrue(rendered.contains("Note: Checked on 3.2"));
    }

    @Test
    void reviewerReturnsVerifiedArticleToUnverifiedWithANewNote() throws SQLException {
        Article aliceArticle = articleService.createArticle(alice, completeDraft());
        verificationService.setStatus(rita, aliceArticle.id(), VerificationStatus.VERIFIED, VERIFY_NOTE);

        Verification recorded = verificationService.setStatus(
                rita, aliceArticle.id(), VerificationStatus.UNVERIFIED, RETURN_NOTE);
        ArticleDetails opened = articleService.getArticleDetails(bob, aliceArticle.id());
        String rendered = new ArticleView().render(opened);

        assertEquals(2, count("verifications"));
        assertEquals(VerificationStatus.UNVERIFIED, recorded.status());
        assertEquals(RETURN_NOTE, recorded.note());
        assertEquals("UNVERIFIED", storedStatus(aliceArticle.id()));
        assertEquals(VerificationStatus.UNVERIFIED, opened.article().status());
        assertTrue(rendered.contains("Status: UNVERIFIED"));
        assertTrue(rendered.contains("Decision: UNVERIFIED"));
        assertTrue(rendered.contains("Note: Needs update on 4.0"));
    }

    @Test
    void reverifyingAnAlreadyVerifiedArticleWritesASecondVerificationRow() throws SQLException {
        Article aliceArticle = articleService.createArticle(alice, completeDraft());
        verificationService.setStatus(rita, aliceArticle.id(), VerificationStatus.VERIFIED, VERIFY_NOTE);

        Verification second = verificationService.setStatus(
                rita, aliceArticle.id(), VerificationStatus.VERIFIED, "Checked again on 3.3");

        assertEquals(2, count("verifications"));
        assertEquals(VerificationStatus.VERIFIED, second.status());
        assertEquals("Checked again on 3.3", verifications.findLatest(aliceArticle.id()).orElseThrow().note());
        assertEquals("VERIFIED", storedStatus(aliceArticle.id()));
    }

    @Test
    void failedArticleStatusUpdateRollsBackTheInsertedVerificationRow() throws SQLException {
        Article aliceArticle = articleService.createArticle(alice, completeDraft());
        failArticleStatusUpdates();

        assertThrows(
                DataAccessException.class,
                () -> verificationService.setStatus(
                        rita, aliceArticle.id(), VerificationStatus.VERIFIED, VERIFY_NOTE));

        assertEquals(0, count("verifications"));
        assertEquals("UNVERIFIED", storedStatus(aliceArticle.id()));
    }

    @Test
    void failedVerificationInsertLeavesTheArticleUnverified() throws SQLException {
        Article aliceArticle = articleService.createArticle(alice, completeDraft());
        failVerificationInserts();

        assertThrows(
                DataAccessException.class,
                () -> verificationService.setStatus(
                        rita, aliceArticle.id(), VerificationStatus.VERIFIED, VERIFY_NOTE));

        assertEquals(0, count("verifications"));
        assertEquals("UNVERIFIED", storedStatus(aliceArticle.id()));
    }

    @Test
    void developerCannotSetStatusAgainstSqlite() throws SQLException {
        Article article = articleService.createArticle(alice, completeDraft());

        AuthorizationException exception = assertThrows(
                AuthorizationException.class,
                () -> verificationService.setStatus(alice, article.id(), VerificationStatus.VERIFIED, VERIFY_NOTE));

        assertEquals(AccessPolicy.REVIEWER_PERMISSION_REQUIRED, exception.getMessage());
        assertEquals(0, count("verifications"));
        assertEquals("UNVERIFIED", storedStatus(article.id()));
    }

    @Test
    void adminCannotSetStatusAgainstSqlite() throws SQLException {
        Article article = articleService.createArticle(alice, completeDraft());

        AuthorizationException exception = assertThrows(
                AuthorizationException.class,
                () -> verificationService.setStatus(ada, article.id(), VerificationStatus.VERIFIED, VERIFY_NOTE));

        assertEquals(AccessPolicy.REVIEWER_PERMISSION_REQUIRED, exception.getMessage());
        assertEquals(0, count("verifications"));
        assertEquals("UNVERIFIED", storedStatus(article.id()));
    }

    private ArticleDraft completeDraft() {
        return ArticleCreationFixtures.completeDraft(sql.id());
    }

    private void failArticleStatusUpdates() throws SQLException {
        try (Statement statement = connectionProvider.connection().createStatement()) {
            statement.execute("""
                    CREATE TRIGGER fail_article_status_update
                    BEFORE UPDATE ON articles
                    BEGIN
                      SELECT RAISE(ABORT, 'forced status update failure');
                    END
                    """);
        }
    }

    private void failVerificationInserts() throws SQLException {
        try (Statement statement = connectionProvider.connection().createStatement()) {
            statement.execute("""
                    CREATE TRIGGER fail_verification_insert
                    BEFORE INSERT ON verifications
                    BEGIN
                      SELECT RAISE(ABORT, 'forced verification insert failure');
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

    private String storedStatus(int articleId) throws SQLException {
        return storedString(articleId, "SELECT verification_status FROM articles WHERE id = ?");
    }

    private String storedUpdatedAt(int articleId) throws SQLException {
        return storedString(articleId, "SELECT updated_at FROM articles WHERE id = ?");
    }

    private int storedCurrentVersion(int articleId) throws SQLException {
        try (var statement = connectionProvider
                .connection()
                .prepareStatement("SELECT current_version FROM articles WHERE id = ?")) {
            statement.setInt(1, articleId);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getInt(1);
            }
        }
    }

    private String storedString(int articleId, String sql) throws SQLException {
        try (var statement = connectionProvider.connection().prepareStatement(sql)) {
            statement.setInt(1, articleId);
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
