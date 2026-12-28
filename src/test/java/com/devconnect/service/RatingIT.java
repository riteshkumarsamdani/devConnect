package com.devconnect.service;

import java.time.Clock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.Category;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.dto.ArticleDetails;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.dto.RatingSummary;
import com.devconnect.dto.SearchCriteria;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.ValidationException;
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
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RatingIT {

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private ArticleService articleService;
    private RatingService ratingService;
    private SearchService searchService;
    private User alice;
    private User bob;
    private User rita;
    private User ada;
    private Category sql;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("rating-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        SqliteUserRepository users = new SqliteUserRepository(connectionProvider);
        SqliteCategoryRepository categories = new SqliteCategoryRepository(connectionProvider);
        SqliteTagRepository tags = new SqliteTagRepository(connectionProvider);
        SqliteArticleRepository articles = new SqliteArticleRepository(connectionProvider);
        SqliteArticleVersionRepository articleVersions = new SqliteArticleVersionRepository(connectionProvider);
        SqliteContributorRepository contributors = new SqliteContributorRepository(connectionProvider, Clock.systemUTC());
        SqliteVerificationRepository verifications = new SqliteVerificationRepository(connectionProvider);
        SqliteRatingRepository ratings = new SqliteRatingRepository(connectionProvider);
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
                new SqliteEncounterRepository(connectionProvider),
                transactionManager,
                new ArticleRevisionWriter(articles, articleVersions, contributors, transactionManager, Clock.systemUTC()), Clock.systemUTC());
        ratingService = new RatingService(accessPolicy, articles, ratings, Clock.systemUTC());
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
    void developerRatesAndReratesArticleAndArticleDetailsReflectsSummaryAgainstSqlite() {
        Article saved = articleService.createArticle(alice, ArticleCreationFixtures.completeDraft(sql.id()));

        ratingService.rate(saved.id(), bob, 4);
        ArticleDetails afterFirst = articleService.getArticleDetails(bob, saved.id());
        ratingService.rate(saved.id(), bob, 2);
        ArticleDetails afterSecond = articleService.getArticleDetails(bob, saved.id());
        ArticleSummary searchRow = search(bob, saved.title()).getFirst();

        assertEquals(4.0, afterFirst.ratingSummary().averageScore().orElseThrow());
        assertEquals(1, afterFirst.ratingSummary().ratingCount());
        assertEquals(2.0, afterSecond.ratingSummary().averageScore().orElseThrow());
        assertEquals(1, afterSecond.ratingSummary().ratingCount());
        assertEquals(Optional.of(2.0), searchRow.averageRating());
        assertEquals(1, searchRow.ratingCount());
    }

    @Test
    void twoUsersRatingFourAndFiveYieldFourPointFiveInDetailsAndSearchAgainstSqlite() {
        Article saved = articleService.createArticle(alice, ArticleCreationFixtures.completeDraft(sql.id()));

        ratingService.rate(saved.id(), bob, 4);
        ratingService.rate(saved.id(), rita, 5);
        ArticleDetails details = articleService.getArticleDetails(bob, saved.id());
        ArticleSummary searchRow = search(bob, saved.title()).getFirst();

        assertEquals(4.5, details.ratingSummary().averageScore().orElseThrow());
        assertEquals(2, details.ratingSummary().ratingCount());
        assertEquals(Optional.of(4.5), searchRow.averageRating());
        assertEquals(2, searchRow.ratingCount());
    }

    @Test
    void unratedArticleHasNoneInDetailsAndNullAverageInSearchAgainstSqlite() {
        Article saved = articleService.createArticle(alice, ArticleCreationFixtures.completeDraft(sql.id()));

        ArticleDetails details = articleService.getArticleDetails(bob, saved.id());
        ArticleSummary searchRow = search(bob, saved.title()).getFirst();

        assertEquals(RatingSummary.none(), details.ratingSummary());
        assertTrue(details.ratingSummary().averageScore().isEmpty());
        assertEquals(0, details.ratingSummary().ratingCount());
        assertTrue(searchRow.averageRating().isEmpty());
        assertEquals(0, searchRow.ratingCount());
    }

    @Test
    void authorCannotRateOwnArticleAgainstSqlite() {
        Article saved = articleService.createArticle(alice, ArticleCreationFixtures.completeDraft(sql.id()));

        ValidationException exception =
                assertThrows(ValidationException.class, () -> ratingService.rate(saved.id(), alice, 4));
        ArticleDetails details = articleService.getArticleDetails(alice, saved.id());

        assertEquals("You cannot rate your own article", exception.getMessage());
        assertEquals(0, details.ratingSummary().ratingCount());
    }

    @Test
    void outOfRangeScoresRejectedAgainstSqlite() {
        Article saved = articleService.createArticle(alice, ArticleCreationFixtures.completeDraft(sql.id()));

        ValidationException zero = assertThrows(
                ValidationException.class, () -> ratingService.rate(saved.id(), bob, 0));
        ValidationException six = assertThrows(
                ValidationException.class, () -> ratingService.rate(saved.id(), bob, 6));
        ArticleDetails details = articleService.getArticleDetails(bob, saved.id());

        assertEquals("Score must be a whole number from 1 to 5", zero.getMessage());
        assertEquals("Score must be a whole number from 1 to 5", six.getMessage());
        assertEquals(0, details.ratingSummary().ratingCount());
    }

    @Test
    void adminCannotRateAgainstSqlite() {
        Article saved = articleService.createArticle(alice, ArticleCreationFixtures.completeDraft(sql.id()));

        AuthorizationException exception = assertThrows(
                AuthorizationException.class, () -> ratingService.rate(saved.id(), ada, 4));

        assertEquals("Developer or reviewer permission is required.", exception.getMessage());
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
}
