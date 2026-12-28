package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.dto.KnowledgeBaseSummary;
import com.devconnect.dto.KnowledgeBaseSummary.TopEncounteredArticle;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.DatabaseInitializer;
import com.devconnect.infra.JdbcTransactionManager;
import com.devconnect.repository.sqlite.SqliteArticleRepository;
import com.devconnect.repository.sqlite.SqliteArticleVersionRepository;
import com.devconnect.repository.sqlite.SqliteCategoryRepository;
import com.devconnect.repository.sqlite.SqliteContributorRepository;
import com.devconnect.repository.sqlite.SqliteEncounterRepository;
import com.devconnect.repository.sqlite.SqliteRatingRepository;
import com.devconnect.repository.sqlite.SqliteReportRepository;
import com.devconnect.repository.sqlite.SqliteTagRepository;
import com.devconnect.repository.sqlite.SqliteUserRepository;
import com.devconnect.repository.sqlite.SqliteVerificationRepository;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ReportIT {

    private static final String SQL_TITLE = "Nightly SQL batch deadlock on parent and child rows";
    private static final String CPP_TITLE = "C++ static library link order leaves undefined references";
    private static final String JAVA_TITLE = "Java JNI UnsatisfiedLinkError for a native library";

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private SqliteUserRepository users;
    private DemoDataService demoDataService;
    private ReportService reportService;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("report-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        users = new SqliteUserRepository(connectionProvider);
        SqliteCategoryRepository categories = new SqliteCategoryRepository(connectionProvider);
        SqliteTagRepository tags = new SqliteTagRepository(connectionProvider);
        SqliteArticleRepository articles = new SqliteArticleRepository(connectionProvider);
        SqliteArticleVersionRepository articleVersions = new SqliteArticleVersionRepository(connectionProvider);
        SqliteContributorRepository contributors = new SqliteContributorRepository(connectionProvider, Clock.systemUTC());
        SqliteVerificationRepository verifications = new SqliteVerificationRepository(connectionProvider);
        SqliteRatingRepository ratings = new SqliteRatingRepository(connectionProvider);
        SqliteEncounterRepository encounters = new SqliteEncounterRepository(connectionProvider);
        SqliteReportRepository reports = new SqliteReportRepository(connectionProvider);
        JdbcTransactionManager transactionManager = new JdbcTransactionManager(connectionProvider);
        AccessPolicy accessPolicy = new AccessPolicy();
        PasswordHasher passwordHasher = new Pbkdf2PasswordHasher();
        ArticleService articleService = new ArticleService(
                accessPolicy,
                new ArticleValidator(categories),
                articles,
                tags,
                categories,
                articleVersions,
                verifications,
                ratings,
                encounters,
                transactionManager,
                new ArticleRevisionWriter(articles, articleVersions, contributors, transactionManager, Clock.systemUTC()), Clock.systemUTC());
        VerificationService verificationService =
                new VerificationService(accessPolicy, articles, verifications, transactionManager, Clock.systemUTC());
        RatingService ratingService = new RatingService(accessPolicy, articles, ratings, Clock.systemUTC());
        demoDataService = new DemoDataService(
                users,
                passwordHasher,
                transactionManager,
                categories,
                articleService,
                verificationService,
                ratingService,
                encounters,
                Clock.systemUTC());
        reportService = new ReportService(accessPolicy, reports);
    }

    @AfterEach
    void tearDown() {
        connectionProvider.close();
    }

    @Test
    void summaryMatchesDemoDataCountsAndHotspotsAgainstSqlite() {
        demoDataService.load();
        User reviewer = users.findByUsername("rita").orElseThrow();

        KnowledgeBaseSummary summary = reportService.knowledgeBaseSummary(reviewer);

        assertEquals(4, summary.totalArticles());
        assertEquals(2, summary.verifiedCount());
        assertEquals(2, summary.unverifiedCount());
        assertEquals(1, countFor(summary, "C++"));
        assertEquals(1, countFor(summary, "Git"));
        assertEquals(1, countFor(summary, "Java"));
        assertEquals(1, countFor(summary, "SQL"));
        assertEquals(0, countFor(summary, "Build & Tooling"));
        assertEquals(0, countFor(summary, "Embedded"));
        assertEquals(0, countFor(summary, "Networking"));
        assertEquals(0, countFor(summary, "Other"));
        assertEquals(
                List.of(SQL_TITLE, CPP_TITLE, JAVA_TITLE),
                summary.topEncountered().stream().map(TopEncounteredArticle::title).toList());
        assertEquals(
                List.of(4, 2, 1),
                summary.topEncountered().stream().map(TopEncounteredArticle::encounterCount).toList());
        assertTrue(summary.topEncountered().stream().noneMatch(row -> "Git".equals(row.technology())));
    }

    @Test
    void emptyDatabaseReturnsZerosAndEmptyTopListAgainstSqlite() {
        User admin = users.save(unsavedUser("ada", Role.ADMIN));

        KnowledgeBaseSummary summary = reportService.knowledgeBaseSummary(admin);

        assertEquals(0, summary.totalArticles());
        assertEquals(0, summary.verifiedCount());
        assertEquals(0, summary.unverifiedCount());
        assertEquals(8, summary.countsByCategory().size());
        assertTrue(summary.countsByCategory().stream().allMatch(count -> count.articleCount() == 0));
        assertEquals(List.of(), summary.topEncountered());
    }

    @Test
    void reviewerAndAdminCanReadSummaryAgainstSqlite() {
        demoDataService.load();
        User reviewer = users.findByUsername("rita").orElseThrow();
        User admin = users.findByUsername("admin").orElseThrow();

        KnowledgeBaseSummary reviewerSummary = reportService.knowledgeBaseSummary(reviewer);
        KnowledgeBaseSummary adminSummary = reportService.knowledgeBaseSummary(admin);

        assertEquals(4, reviewerSummary.totalArticles());
        assertEquals(reviewerSummary, adminSummary);
    }

    @Test
    void developerCannotReadSummaryAgainstSqlite() {
        User developer = users.save(unsavedUser("alice", Role.DEVELOPER));

        AuthorizationException exception = assertThrows(
                AuthorizationException.class, () -> reportService.knowledgeBaseSummary(developer));

        assertEquals("Reviewer or admin permission is required.", exception.getMessage());
    }

    private static int countFor(KnowledgeBaseSummary summary, String technology) {
        return summary.countsByCategory().stream()
                .filter(count -> technology.equals(count.technology()))
                .findFirst()
                .orElseThrow()
                .articleCount();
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
