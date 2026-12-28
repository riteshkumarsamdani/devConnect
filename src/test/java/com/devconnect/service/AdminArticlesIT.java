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
import com.devconnect.dto.AdminArticleItem;
import com.devconnect.dto.ArticleDraft;
import com.devconnect.dto.ArticleEdit;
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
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AdminArticlesIT {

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
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("admin-articles-it.db"));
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
    void adminListsFiveArticlesInMixedStatusWithAuthorAndVersionAgainstSqlite() {
        Article first = articleService.createArticle(alice, namedDraft("Alice unverified"));
        Article second = articleService.createArticle(bob, namedDraft("Bob unverified"));
        Article third = articleService.createArticle(alice, namedDraft("Alice verified"));
        Article fourth = articleService.createArticle(bob, namedDraft("Bob verified"));
        Article fifth = articleService.createArticle(alice, namedDraft("Alice edited"));
        verificationService.setStatus(rita, third.id(), VerificationStatus.VERIFIED, "Reproduced the fix.");
        verificationService.setStatus(rita, fourth.id(), VerificationStatus.VERIFIED, "Confirmed the workaround.");
        articleService.editArticle(bob, fifth.id(), editedTitle("Alice edited v2"), "Clarified the lock order");

        List<AdminArticleItem> listed = articleService.listAll(admin);

        assertEquals(5, listed.size());
        assertEquals(
                new AdminArticleItem(
                        first.id(), "Alice unverified", "SQL", VerificationStatus.UNVERIFIED, alice.fullName(), 1),
                listed.get(0));
        assertEquals(
                new AdminArticleItem(
                        second.id(), "Bob unverified", "SQL", VerificationStatus.UNVERIFIED, bob.fullName(), 1),
                listed.get(1));
        assertEquals(
                new AdminArticleItem(
                        third.id(), "Alice verified", "SQL", VerificationStatus.VERIFIED, alice.fullName(), 1),
                listed.get(2));
        assertEquals(
                new AdminArticleItem(
                        fourth.id(), "Bob verified", "SQL", VerificationStatus.VERIFIED, bob.fullName(), 1),
                listed.get(3));
        assertEquals(
                new AdminArticleItem(
                        fifth.id(), "Alice edited v2", "SQL", VerificationStatus.UNVERIFIED, alice.fullName(), 2),
                listed.get(4));
    }

    @Test
    void listAllReturnsEmptyListWhenNoArticlesExistAgainstSqlite() {
        List<AdminArticleItem> listed = articleService.listAll(admin);

        assertTrue(listed.isEmpty());
    }

    @Test
    void developerCannotListAllArticlesAgainstSqlite() {
        AuthorizationException exception =
                assertThrows(AuthorizationException.class, () -> articleService.listAll(alice));

        assertEquals("Admin permission is required.", exception.getMessage());
    }

    @Test
    void reviewerCannotListAllArticlesAgainstSqlite() {
        AuthorizationException exception =
                assertThrows(AuthorizationException.class, () -> articleService.listAll(rita));

        assertEquals("Admin permission is required.", exception.getMessage());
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
