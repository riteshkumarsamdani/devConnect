package com.devconnect.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Category;
import com.devconnect.domain.Encounter;
import com.devconnect.domain.Rating;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.KnowledgeBaseSummary;
import com.devconnect.dto.KnowledgeBaseSummary.CategoryCount;
import com.devconnect.dto.KnowledgeBaseSummary.TopEncounteredArticle;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.DatabaseInitializer;
import com.devconnect.repository.sqlite.SqliteArticleRepository;
import com.devconnect.repository.sqlite.SqliteCategoryRepository;
import com.devconnect.repository.sqlite.SqliteEncounterRepository;
import com.devconnect.repository.sqlite.SqliteRatingRepository;
import com.devconnect.repository.sqlite.SqliteReportRepository;
import com.devconnect.repository.sqlite.SqliteUserRepository;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SqliteReportRepositoryIT {

    private static final LocalDate FIRST_DAY = LocalDate.of(2026, 12, 21);
    private static final LocalDateTime RATED_AT = LocalDateTime.of(2026, 12, 21, 11, 0);

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private SqliteReportRepository reports;
    private SqliteArticleRepository articles;
    private SqliteEncounterRepository encounters;
    private SqliteRatingRepository ratings;
    private User alice;
    private User bob;
    private User cara;
    private Category sql;
    private Category java;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("report-repository-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        SqliteUserRepository users = new SqliteUserRepository(connectionProvider);
        SqliteCategoryRepository categories = new SqliteCategoryRepository(connectionProvider);
        articles = new SqliteArticleRepository(connectionProvider);
        encounters = new SqliteEncounterRepository(connectionProvider);
        ratings = new SqliteRatingRepository(connectionProvider);
        reports = new SqliteReportRepository(connectionProvider);
        alice = users.save(RepositoryFixtures.unsavedAlice());
        bob = users.save(RepositoryFixtures.unsavedUser("bob", "bob@devconnect.local"));
        cara = users.save(RepositoryFixtures.unsavedUser("cara", "cara@devconnect.local"));
        sql = categories.findByName("SQL").orElseThrow();
        java = categories.findByName("Java").orElseThrow();
    }

    @AfterEach
    void tearDown() {
        connectionProvider.close();
    }

    @Test
    void emptyDatabaseReturnsZerosAllSeededCategoriesAndEmptyTopList() {
        KnowledgeBaseSummary summary = reports.summarize(5);

        assertEquals(0, summary.totalArticles());
        assertEquals(0, summary.verifiedCount());
        assertEquals(0, summary.unverifiedCount());
        assertEquals(8, summary.countsByCategory().size());
        assertTrue(summary.countsByCategory().stream().allMatch(count -> count.articleCount() == 0));
        assertEquals(
                List.of(
                        "Build & Tooling",
                        "C++",
                        "Embedded",
                        "Git",
                        "Java",
                        "Networking",
                        "Other",
                        "SQL"),
                summary.countsByCategory().stream().map(CategoryCount::technology).toList());
        assertEquals(List.of(), summary.topEncountered());
    }

    @Test
    void countsVerifiedUnverifiedAndArticlesPerTechnology() {
        int verifiedSql = insertNamed("Nightly batch deadlock", sql);
        int unverifiedSql = insertNamed("Lock wait timeout", sql);
        insertNamed("Java leak", java);
        articles.updateVerificationStatus(verifiedSql, VerificationStatus.VERIFIED);

        KnowledgeBaseSummary summary = reports.summarize(5);

        assertEquals(3, summary.totalArticles());
        assertEquals(1, summary.verifiedCount());
        assertEquals(2, summary.unverifiedCount());
        assertEquals(2, countFor(summary, "SQL"));
        assertEquals(1, countFor(summary, "Java"));
        assertEquals(0, countFor(summary, "Git"));
        assertEquals(unverifiedSql, articles.findById(unverifiedSql).orElseThrow().id());
    }

    @Test
    void topLimitReturnsAtMostFiveAndExcludesZeroEncounterArticles() {
        int nightly = insertNamed("Nightly batch deadlock", sql);
        int alpha = insertNamed("Alpha leak", sql);
        int beta = insertNamed("beta timeout", sql);
        int cache = insertNamed("Cache stampede", sql);
        int pool = insertNamed("Connection pool exhausted", sql);
        int javaLeak = insertNamed("Java leak", java);
        insertNamed("Unused article", sql);
        logEncounters(nightly, 3);
        logEncounters(alpha, 2);
        logEncounters(beta, 2);
        logEncounters(cache, 1);
        logEncounters(pool, 1);
        logEncounters(javaLeak, 1);

        KnowledgeBaseSummary summary = reports.summarize(5);

        assertEquals(5, summary.topEncountered().size());
        assertEquals(
                List.of(
                        "Nightly batch deadlock",
                        "Alpha leak",
                        "beta timeout",
                        "Cache stampede",
                        "Connection pool exhausted"),
                summary.topEncountered().stream().map(TopEncounteredArticle::title).toList());
        assertTrue(summary.topEncountered().stream().noneMatch(row -> "Java leak".equals(row.title())));
        assertTrue(summary.topEncountered().stream().noneMatch(row -> "Unused article".equals(row.title())));
    }

    @Test
    void tieBreakOrdersCaseInsensitivelyByTitle() {
        int beta = insertNamed("beta leak", sql);
        int alpha = insertNamed("Alpha leak", sql);
        logEncounters(beta, 1);
        logEncounters(alpha, 1);

        KnowledgeBaseSummary summary = reports.summarize(5);

        assertEquals(
                List.of("Alpha leak", "beta leak"),
                summary.topEncountered().stream().map(TopEncounteredArticle::title).toList());
    }

    @Test
    void ratingsDoNotMultiplyEncounterCounts() {
        int articleId = insertNamed("Nightly batch deadlock", sql);
        encounters.addIfAbsent(new Encounter(0, articleId, bob, FIRST_DAY));
        encounters.addIfAbsent(new Encounter(0, articleId, cara, FIRST_DAY));
        ratings.saveOrUpdate(new Rating(0, articleId, bob, 4, RATED_AT));
        ratings.saveOrUpdate(new Rating(0, articleId, cara, 5, RATED_AT));

        KnowledgeBaseSummary summary = reports.summarize(5);

        assertEquals(1, summary.topEncountered().size());
        assertEquals(articleId, summary.topEncountered().getFirst().id());
        assertEquals(2, summary.topEncountered().getFirst().encounterCount());
    }

    private int insertNamed(String title, Category category) {
        return articles.insert(RepositoryFixtures.unsavedArticle(title, alice, category));
    }

    private void logEncounters(int articleId, int count) {
        List<User> actors = List.of(alice, bob, cara);
        for (int index = 0; index < count; index++) {
            encounters.addIfAbsent(new Encounter(0, articleId, actors.get(index), FIRST_DAY));
        }
    }

    private static int countFor(KnowledgeBaseSummary summary, String technology) {
        return summary.countsByCategory().stream()
                .filter(count -> technology.equals(count.technology()))
                .findFirst()
                .orElseThrow()
                .articleCount();
    }
}
