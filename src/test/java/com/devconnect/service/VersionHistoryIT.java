package com.devconnect.service;

import java.time.Clock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.ArticleVersion;
import com.devconnect.domain.Category;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ArticleDraft;
import com.devconnect.dto.ArticleEdit;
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
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class VersionHistoryIT {

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private ArticleService articleService;
    private User developer;
    private User reviewer;
    private User admin;
    private Category sql;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("version-history-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        SqliteUserRepository users = new SqliteUserRepository(connectionProvider);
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
    void twoEditsLeaveHistoryVersionsOneAndTwoAndKeepTheLiveArticleAtVersionThree() {
        Article created = articleService.createArticle(developer, completeDraft());
        articleService.editArticle(reviewer, created.id(), editedTitle("Reviewer rewrite"), "Reviewer clarification");
        articleService.editArticle(developer, created.id(), editedTitle("Author rewrite"), "Author clarification");

        List<ArticleVersion> history = articleService.listVersions(developer, created.id());
        Article live = articleService.getArticleDetails(developer, created.id()).article();

        assertEquals(List.of(1, 2), history.stream().map(ArticleVersion::versionNumber).toList());
        assertEquals(3, live.currentVersion());
        assertEquals(VerificationStatus.UNVERIFIED, live.status());
        assertEquals(developer.id(), live.author().id());
    }

    @Test
    void firstStoredSnapshotEqualsTheOriginalArticleText() {
        Article created = articleService.createArticle(developer, completeDraft());
        articleService.editArticle(reviewer, created.id(), editedTitle("Reviewer rewrite"), "Reviewer clarification");
        articleService.editArticle(developer, created.id(), editedTitle("Author rewrite"), "Author clarification");

        ArticleVersion firstVersion = articleService.getVersion(developer, created.id(), 1);

        assertEquals(ArticleSnapshotFormatter.format(created), firstVersion.snapshot());
    }

    @Test
    void secondStoredSnapshotContainsTheVersionTwoTitleBodyAndChangeNote() {
        Article created = articleService.createArticle(developer, completeDraft());
        articleService.editArticle(reviewer, created.id(), editedTitle("Reviewer rewrite"), "Reviewer clarification");
        articleService.editArticle(developer, created.id(), editedTitle("Author rewrite"), "Author clarification");

        ArticleVersion secondVersion = articleService.getVersion(developer, created.id(), 2);

        assertTrue(secondVersion.snapshot().contains("Reviewer rewrite"));
        assertTrue(secondVersion.snapshot().contains("Two updates wait on each other."));
        assertEquals("Author clarification", secondVersion.changeNote());
    }

    @Test
    void missingVersionNumberIsRejected() {
        Article created = articleService.createArticle(developer, completeDraft());

        NotFoundException exception = assertThrows(
                NotFoundException.class, () -> articleService.getVersion(developer, created.id(), 7));

        assertEquals("Version 7 was not found.", exception.getMessage());
    }

    @Test
    void listingVersionsForAMissingArticleIsRejected() {
        NotFoundException exception = assertThrows(
                NotFoundException.class, () -> articleService.listVersions(developer, 999));

        assertEquals("Article 999 was not found.", exception.getMessage());
    }

    @Test
    void readingAVersionForAMissingArticleIsRejected() {
        NotFoundException exception = assertThrows(
                NotFoundException.class, () -> articleService.getVersion(developer, 999, 1));

        assertEquals("Article 999 was not found.", exception.getMessage());
    }

    @Test
    void adminCannotListVersions() {
        Article created = articleService.createArticle(developer, completeDraft());

        AuthorizationException exception = assertThrows(
                AuthorizationException.class, () -> articleService.listVersions(admin, created.id()));

        assertEquals(AccessPolicy.AUTHOR_PERMISSION_REQUIRED, exception.getMessage());
    }

    @Test
    void adminCannotReadAVersion() {
        Article created = articleService.createArticle(developer, completeDraft());

        AuthorizationException exception = assertThrows(
                AuthorizationException.class, () -> articleService.getVersion(admin, created.id(), 1));

        assertEquals(AccessPolicy.AUTHOR_PERMISSION_REQUIRED, exception.getMessage());
    }

    @Test
    void newlyCreatedArticleHasEmptyHistoryAndStaysUnverified() {
        Article created = articleService.createArticle(developer, completeDraft());

        List<ArticleVersion> history = articleService.listVersions(developer, created.id());
        Article live = articleService.getArticleDetails(developer, created.id()).article();

        assertTrue(history.isEmpty());
        assertEquals(VerificationStatus.UNVERIFIED, live.status());
        assertEquals(1, live.currentVersion());
    }

    private ArticleDraft completeDraft() {
        return ArticleCreationFixtures.completeDraft(
                sql.id(),
                List.of("locking"),
                List.of(ArticleCreationFixtures.solutionWithSnippets(
                        ArticleCreationFixtures.snippet("SQL", "LOCK TABLE parent;"),
                        new SnippetDraft("SQL", "LOCK TABLE child;", "Then lock the child."))));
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
