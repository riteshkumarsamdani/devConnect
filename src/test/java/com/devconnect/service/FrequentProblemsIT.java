package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.Category;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.dto.ArticleDraft;
import com.devconnect.dto.ArticleSummary;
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
import com.devconnect.repository.sqlite.SqliteTagRepository;
import com.devconnect.repository.sqlite.SqliteUserRepository;
import com.devconnect.repository.sqlite.SqliteVerificationRepository;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FrequentProblemsIT {

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private ArticleService articleService;
    private EncounterService encounterService;
    private RatingService ratingService;
    private User alice;
    private User bob;
    private User rita;
    private User ada;
    private Category sql;
    private Category java;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("frequent-problems-it.db"));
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
        encounterService = new EncounterService(accessPolicy, articles, encounters, Clock.systemDefaultZone());
        ratingService = new RatingService(accessPolicy, articles, ratings, Clock.systemUTC());
        alice = users.save(unsavedUser("alice", Role.DEVELOPER));
        bob = users.save(unsavedUser("bob", Role.DEVELOPER));
        rita = users.save(unsavedUser("rita", Role.REVIEWER));
        ada = users.save(unsavedUser("ada", Role.ADMIN));
        sql = categories.findByName("SQL").orElseThrow();
        java = categories.findByName("Java").orElseThrow();
    }

    @AfterEach
    void tearDown() {
        connectionProvider.close();
    }

    @Test
    void frequentProblemsExcludesZeroCountOrdersByCountDescThenTitleAscWithoutRatingMultiplication() {
        Article unused = createNamed(alice, sql, "Unused article");
        Article beta = createNamed(alice, sql, "beta leak");
        Article alpha = createNamed(alice, sql, "Alpha deadlock");
        Article top = createNamed(alice, sql, "Nightly batch deadlock");
        encounterService.logEncounter(top.id(), alice);
        encounterService.logEncounter(top.id(), bob);
        encounterService.logEncounter(top.id(), rita);
        encounterService.logEncounter(beta.id(), bob);
        encounterService.logEncounter(alpha.id(), bob);
        ratingService.rate(top.id(), bob, 4);
        ratingService.rate(top.id(), rita, 5);

        List<ArticleSummary> frequent = encounterService.getFrequentProblems(bob, Optional.empty());

        assertEquals(3, frequent.size());
        assertEquals(
                List.of("Nightly batch deadlock", "Alpha deadlock", "beta leak"),
                frequent.stream().map(ArticleSummary::title).toList());
        assertEquals(3, frequent.getFirst().encounterCount());
        assertEquals(2, frequent.getFirst().ratingCount());
        assertEquals(Optional.of(4.5), frequent.getFirst().averageRating());
        assertEquals(0, frequent.stream().filter(row -> row.id() == unused.id()).count());
    }

    @Test
    void frequentProblemsInCategoryFiltersToRequestedCategoryAgainstSqlite() {
        Article sqlArticle = createNamed(alice, sql, "SQL deadlock");
        Article javaArticle = createNamed(alice, java, "Java leak");
        encounterService.logEncounter(sqlArticle.id(), bob);
        encounterService.logEncounter(javaArticle.id(), bob);

        List<ArticleSummary> frequent = encounterService.getFrequentProblems(bob, Optional.of(sql.id()));

        assertEquals(1, frequent.size());
        assertEquals(sqlArticle.id(), frequent.getFirst().id());
        assertEquals("SQL deadlock", frequent.getFirst().title());
        assertEquals("SQL", frequent.getFirst().technology());
    }

    @Test
    void frequentProblemsReturnsEmptyListWhenNoEncountersExistAgainstSqlite() {
        createNamed(alice, sql, "Unused article");

        List<ArticleSummary> frequent = encounterService.getFrequentProblems(bob, Optional.empty());

        assertEquals(List.of(), frequent);
    }

    @Test
    void frequentProblemsLeavesAverageNullForUnratedEncounteredArticleAgainstSqlite() {
        Article saved = createNamed(alice, sql, "Unrated deadlock");
        encounterService.logEncounter(saved.id(), bob);

        List<ArticleSummary> frequent = encounterService.getFrequentProblems(bob, Optional.empty());

        assertEquals(1, frequent.size());
        assertEquals(saved.id(), frequent.getFirst().id());
        assertEquals(1, frequent.getFirst().encounterCount());
        assertEquals(0, frequent.getFirst().ratingCount());
        assertTrue(frequent.getFirst().averageRating().isEmpty());
    }

    @Test
    void adminCannotViewFrequentProblemsAgainstSqlite() {
        Article saved = createNamed(alice, sql, "Nightly batch deadlock");
        encounterService.logEncounter(saved.id(), bob);

        AuthorizationException exception = assertThrows(
                AuthorizationException.class,
                () -> encounterService.getFrequentProblems(ada, Optional.empty()));

        assertEquals("Developer or reviewer permission is required.", exception.getMessage());
    }

    private Article createNamed(User author, Category category, String title) {
        ArticleDraft draft = ArticleCreationFixtures.completeDraft(category.id());
        return articleService.createArticle(
                author,
                new ArticleDraft(
                        title,
                        draft.categoryId(),
                        draft.problemDescription(),
                        draft.environment(),
                        draft.rootCause(),
                        draft.troubleshootingSteps(),
                        draft.tags(),
                        draft.solutions()));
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
