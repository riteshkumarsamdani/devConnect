package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.ArticleVersion;
import com.devconnect.domain.Category;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.domain.Verification;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ArticleDetails;
import com.devconnect.dto.ArticleDraft;
import com.devconnect.dto.SnippetDraft;
import com.devconnect.exception.AuthorizationException;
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
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OpenArticleIT {

    private static final LocalDateTime SAVED_AT = LocalDateTime.of(2026, 12, 22, 9, 15);
    private static final LocalDateTime REVIEWED_AT = LocalDateTime.of(2026, 12, 22, 14, 0);

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private ArticleService articleService;
    private SqliteArticleVersionRepository articleVersions;
    private SqliteContributorRepository contributors;
    private SqliteVerificationRepository verifications;
    private User developer;
    private User reviewer;
    private User admin;
    private User contributor;
    private Category sql;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("open-article-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        SqliteUserRepository users = new SqliteUserRepository(connectionProvider);
        SqliteCategoryRepository categories = new SqliteCategoryRepository(connectionProvider);
        SqliteTagRepository tags = new SqliteTagRepository(connectionProvider);
        SqliteArticleRepository articles = new SqliteArticleRepository(connectionProvider);
        articleVersions = new SqliteArticleVersionRepository(connectionProvider);
        contributors = new SqliteContributorRepository(connectionProvider, Clock.systemUTC());
        verifications = new SqliteVerificationRepository(connectionProvider);
        JdbcTransactionManager transactionManager = new JdbcTransactionManager(connectionProvider);
        articleService = new ArticleService(
                new AccessPolicy(),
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
        developer = users.save(unsavedUser("alice", Role.DEVELOPER));
        reviewer = users.save(unsavedUser("rita", Role.REVIEWER));
        admin = users.save(unsavedUser("ada", Role.ADMIN));
        contributor = users.save(unsavedUser("cara", Role.DEVELOPER));
        sql = categories.findByName("SQL").orElseThrow();
    }

    @AfterEach
    void tearDown() {
        connectionProvider.close();
    }

    @Test
    void createdArticleOpensWithVersionOneAndNoVerificationHistory() {
        Article saved = articleService.createArticle(developer, completeDraft());

        ArticleDetails details = articleService.getArticleDetails(developer, saved.id());

        assertEquals(saved.id(), details.article().id());
        assertEquals("Nightly batch deadlock", details.article().title());
        assertEquals("SQL", details.article().category().name());
        assertEquals("locking", details.article().tags().getFirst().name());
        assertEquals("Two updates wait on each other.", details.article().problemDescription());
        assertEquals("PostgreSQL 16", details.article().environment());
        assertEquals("Lock order differs between jobs.", details.article().rootCause());
        assertEquals("Lock the parent row first.", details.article().troubleshootingSteps());
        assertEquals(1, details.article().solutions().size());
        assertEquals(2, details.article().solutions().getFirst().snippets().size());
        assertEquals(
                "LOCK TABLE parent;",
                details.article().solutions().getFirst().snippets().getFirst().codeText());
        assertEquals(developer.fullName(), details.authorName());
        assertTrue(details.contributorNames().isEmpty());
        assertEquals(1, details.article().currentVersion());
        assertEquals(VerificationStatus.UNVERIFIED, details.article().status());
        assertTrue(details.latestVerification().isEmpty());
        assertTrue(details.versions().isEmpty());
    }

    @Test
    void reopenedArticleIncludesContributorHistoryAndLatestVerification() {
        Article saved = articleService.createArticle(developer, completeDraft());
        contributors.addIfAbsent(saved.id(), contributor.id());
        ArticleVersion history = articleVersions.insert(historyRow(saved.id()));
        Verification verification = verifications.insert(verificationRecord(saved.id()));

        ArticleDetails details = articleService.getArticleDetails(developer, saved.id());

        assertEquals(List.of(contributor.fullName()), details.contributorNames());
        assertEquals(1, details.versions().size());
        assertEquals(history.versionNumber(), details.versions().getFirst().versionNumber());
        assertEquals(history.changeNote(), details.versions().getFirst().changeNote());
        assertEquals(developer.fullName(), details.versions().getFirst().editor().fullName());
        assertEquals(1, details.article().currentVersion());
        assertEquals(verification.id(), details.latestVerification().orElseThrow().id());
        assertEquals(VerificationStatus.VERIFIED, details.latestVerification().orElseThrow().status());
        assertEquals(reviewer.fullName(), details.latestVerification().orElseThrow().reviewer().fullName());
        assertEquals(REVIEWED_AT, details.latestVerification().orElseThrow().reviewedAt());
        assertEquals("Reproduced the fix.", details.latestVerification().orElseThrow().note());
    }

    @Test
    void missingIdIsRejected() {
        NotFoundException exception = assertThrows(
                NotFoundException.class, () -> articleService.getArticleDetails(developer, 999));

        assertEquals("Article 999 was not found.", exception.getMessage());
    }

    @Test
    void adminCannotOpenAnArticle() {
        Article saved = articleService.createArticle(developer, completeDraft());

        AuthorizationException exception = assertThrows(
                AuthorizationException.class, () -> articleService.getArticleDetails(admin, saved.id()));

        assertEquals(AccessPolicy.AUTHOR_PERMISSION_REQUIRED, exception.getMessage());
    }

    private ArticleDraft completeDraft() {
        return ArticleCreationFixtures.completeDraft(
                sql.id(),
                List.of("locking"),
                List.of(ArticleCreationFixtures.solutionWithSnippets(
                        ArticleCreationFixtures.snippet("SQL", "LOCK TABLE parent;"),
                        new SnippetDraft("SQL", "LOCK TABLE child;", "Then lock the child."))));
    }

    private ArticleVersion historyRow(int articleId) {
        return new ArticleVersion(0, articleId, 1, "Initial snapshot", "Initial draft", developer, SAVED_AT);
    }

    private Verification verificationRecord(int articleId) {
        return new Verification(
                0, articleId, VerificationStatus.VERIFIED, reviewer, "Reproduced the fix.", REVIEWED_AT);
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
