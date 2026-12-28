package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.Category;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.dto.ArticleDetails;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.dto.SearchCriteria;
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
import com.devconnect.repository.sqlite.SqliteSearchRepository;
import com.devconnect.repository.sqlite.SqliteTagRepository;
import com.devconnect.repository.sqlite.SqliteUserRepository;
import com.devconnect.repository.sqlite.SqliteVerificationRepository;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EncounterIT {

    private static final LocalDate FIRST_DAY = LocalDate.of(2026, 12, 21);

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private ArticleService articleService;
    private EncounterService encounterService;
    private SearchService searchService;
    private MutableClock clock;
    private User alice;
    private User bob;
    private User rita;
    private User ada;
    private Category sql;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("encounter-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        SqliteUserRepository users = new SqliteUserRepository(connectionProvider);
        SqliteCategoryRepository categories = new SqliteCategoryRepository(connectionProvider);
        SqliteTagRepository tags = new SqliteTagRepository(connectionProvider);
        SqliteArticleRepository articles = new SqliteArticleRepository(connectionProvider);
        SqliteArticleVersionRepository articleVersions = new SqliteArticleVersionRepository(connectionProvider);
        SqliteContributorRepository contributors = new SqliteContributorRepository(connectionProvider, Clock.systemUTC());
        SqliteVerificationRepository verifications = new SqliteVerificationRepository(connectionProvider);
        SqliteRatingRepository ratings = new SqliteRatingRepository(connectionProvider);
        SqliteEncounterRepository encounters = new SqliteEncounterRepository(connectionProvider);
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
                ratings,
                encounters,
                transactionManager,
                new ArticleRevisionWriter(articles, articleVersions, contributors, transactionManager, Clock.systemUTC()), Clock.systemUTC());
        clock = new MutableClock(FIRST_DAY);
        encounterService = new EncounterService(accessPolicy, articles, encounters, clock);
        searchService = new SearchService(accessPolicy, new SqliteSearchRepository(connectionProvider));
        alice = users.save(unsavedUser("alice", Role.DEVELOPER));
        bob = users.save(unsavedUser("bob", Role.DEVELOPER));
        rita = users.save(unsavedUser("rita", Role.REVIEWER));
        ada = users.save(unsavedUser("ada", Role.ADMIN));
        sql = categories.findByName("SQL").orElseThrow();
    }

    @AfterEach
    void tearDown() {
        connectionProvider.close();
    }

    @Test
    void logEncounterIncrementsDetailsAndSearchCountsAgainstSqlite() {
        Article saved = articleService.createArticle(alice, ArticleCreationFixtures.completeDraft(sql.id()));

        boolean added = encounterService.logEncounter(saved.id(), bob);
        ArticleDetails details = articleService.getArticleDetails(bob, saved.id());
        ArticleSummary searchRow = search(bob, saved.title()).getFirst();

        assertTrue(added);
        assertEquals(1, details.encounterCount());
        assertEquals(1, searchRow.encounterCount());
    }

    @Test
    void secondLogSameDayReturnsFalseAndLeavesCountUnchangedAgainstSqlite() {
        Article saved = articleService.createArticle(alice, ArticleCreationFixtures.completeDraft(sql.id()));
        encounterService.logEncounter(saved.id(), bob);

        boolean added = encounterService.logEncounter(saved.id(), bob);
        ArticleDetails details = articleService.getArticleDetails(bob, saved.id());
        ArticleSummary searchRow = search(bob, saved.title()).getFirst();

        assertFalse(added);
        assertEquals(1, details.encounterCount());
        assertEquals(1, searchRow.encounterCount());
    }

    @Test
    void logNextDayIncrementsCountAgainstSqlite() {
        Article saved = articleService.createArticle(alice, ArticleCreationFixtures.completeDraft(sql.id()));
        encounterService.logEncounter(saved.id(), bob);
        clock.advanceOneDay();

        boolean added = encounterService.logEncounter(saved.id(), bob);
        ArticleDetails details = articleService.getArticleDetails(bob, saved.id());

        assertTrue(added);
        assertEquals(2, details.encounterCount());
    }

    @Test
    void authorCanLogOwnArticleEncounterAgainstSqlite() {
        Article saved = articleService.createArticle(alice, ArticleCreationFixtures.completeDraft(sql.id()));

        boolean added = encounterService.logEncounter(saved.id(), alice);
        ArticleDetails details = articleService.getArticleDetails(alice, saved.id());

        assertTrue(added);
        assertEquals(1, details.encounterCount());
    }

    @Test
    void adminCannotLogEncounterAgainstSqlite() {
        Article saved = articleService.createArticle(alice, ArticleCreationFixtures.completeDraft(sql.id()));

        AuthorizationException exception = assertThrows(
                AuthorizationException.class, () -> encounterService.logEncounter(saved.id(), ada));
        ArticleDetails details = articleService.getArticleDetails(bob, saved.id());

        assertEquals("Developer or reviewer permission is required.", exception.getMessage());
        assertEquals(0, details.encounterCount());
    }

    private List<ArticleSummary> search(User actor, String keyword) {
        return searchService.search(actor, new SearchCriteria(keyword, null, null, null));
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

    private static final class MutableClock extends Clock {

        private final ZoneOffset zone = ZoneOffset.UTC;
        private Instant instant;

        private MutableClock(LocalDate date) {
            this.instant = date.atStartOfDay(zone).toInstant();
        }

        private void advanceOneDay() {
            instant = instant.plus(Duration.ofDays(1));
        }

        @Override
        public ZoneOffset getZone() {
            return zone;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return Clock.fixed(instant, zone);
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
