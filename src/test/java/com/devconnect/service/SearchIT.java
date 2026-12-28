package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.Category;
import com.devconnect.domain.Encounter;
import com.devconnect.domain.Rating;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ArticleDraft;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.dto.SearchCriteria;
import com.devconnect.dto.SnippetDraft;
import com.devconnect.dto.SolutionDraft;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.ValidationException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.DatabaseInitializer;
import com.devconnect.infra.JdbcTransactionManager;
import com.devconnect.repository.sqlite.SqliteArticleRepository;
import com.devconnect.repository.sqlite.SqliteArticleVersionRepository;
import com.devconnect.repository.sqlite.SqliteCategoryRepository;
import com.devconnect.repository.sqlite.SqliteContributorRepository;
import com.devconnect.repository.sqlite.SqliteSearchRepository;
import com.devconnect.repository.sqlite.SqliteTagRepository;
import com.devconnect.repository.sqlite.SqliteUserRepository;
import com.devconnect.repository.sqlite.SqliteEncounterRepository;
import com.devconnect.repository.sqlite.SqliteRatingRepository;
import com.devconnect.repository.sqlite.SqliteVerificationRepository;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SearchIT {

    @TempDir
    Path tempDirectory;

    private ConnectionProvider connectionProvider;
    private ArticleService articleService;
    private SearchService searchService;
    private SqliteArticleRepository articles;
    private SqliteRatingRepository ratings;
    private SqliteEncounterRepository encounters;
    private User developer;
    private User bob;
    private User rita;
    private User admin;
    private Category sql;
    private Category embedded;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("search-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        SqliteUserRepository users = new SqliteUserRepository(connectionProvider);
        SqliteCategoryRepository categories = new SqliteCategoryRepository(connectionProvider);
        SqliteTagRepository tags = new SqliteTagRepository(connectionProvider);
        articles = new SqliteArticleRepository(connectionProvider);
        SqliteArticleVersionRepository articleVersions = new SqliteArticleVersionRepository(connectionProvider);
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
                new ArticleRevisionWriter(
                        articles,
                        articleVersions,
                        new SqliteContributorRepository(connectionProvider, Clock.systemUTC()),
                        transactionManager, Clock.systemUTC()), Clock.systemUTC());
        ratings = new SqliteRatingRepository(connectionProvider);
        encounters = new SqliteEncounterRepository(connectionProvider);
        searchService = new SearchService(new AccessPolicy(), new SqliteSearchRepository(connectionProvider));
        developer = users.save(unsavedUser("alice", Role.DEVELOPER));
        bob = users.save(unsavedUser("bob", Role.DEVELOPER));
        rita = users.save(unsavedUser("rita", Role.REVIEWER));
        admin = users.save(unsavedUser("ada", Role.ADMIN));
        sql = categories.findByName("SQL").orElseThrow();
        embedded = categories.findByName("Embedded").orElseThrow();
    }

    @AfterEach
    void tearDown() {
        connectionProvider.close();
    }

    @Test
    void titleMatchIsCaseInsensitive() {
        Article saved = createArticle(draft("TitleTokenAlpha", genericProblem(), genericEnvironment(),
                genericRootCause(), genericSteps(), List.of(), genericSolutions()));

        assertSingleMatch(saved, "titletokenalpha");
    }

    @Test
    void problemDescriptionMatchIsCaseInsensitive() {
        Article saved = createArticle(draft(genericTitle(), "ProblemTokenBravo", genericEnvironment(),
                genericRootCause(), genericSteps(), List.of(), genericSolutions()));

        assertSingleMatch(saved, "problemtokenbravo");
    }

    @Test
    void environmentMatchIsCaseInsensitive() {
        Article saved = createArticle(draft(genericTitle(), genericProblem(), "EnvironmentTokenCharlie",
                genericRootCause(), genericSteps(), List.of(), genericSolutions()));

        assertSingleMatch(saved, "environmenttokencharlie");
    }

    @Test
    void rootCauseMatchIsCaseInsensitive() {
        Article saved = createArticle(draft(genericTitle(), genericProblem(), genericEnvironment(),
                "RootCauseTokenDelta", genericSteps(), List.of(), genericSolutions()));

        assertSingleMatch(saved, "rootcausetokendelta");
    }

    @Test
    void troubleshootingStepsMatchIsCaseInsensitive() {
        Article saved = createArticle(draft(genericTitle(), genericProblem(), genericEnvironment(),
                genericRootCause(), "StepsTokenEcho", List.of(), genericSolutions()));

        assertSingleMatch(saved, "stepstokenecho");
    }

    @Test
    void solutionTitleMatchIsCaseInsensitive() {
        Article saved = createArticle(draft(
                genericTitle(),
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of(),
                List.of(new SolutionDraft("SolutionTitleTokenFoxtrot", genericSolutionExplanation(), List.of()))));

        assertSingleMatch(saved, "solutiontitletokenfoxtrot");
    }

    @Test
    void solutionExplanationMatchIsCaseInsensitive() {
        Article saved = createArticle(draft(
                genericTitle(),
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of(),
                List.of(new SolutionDraft(genericSolutionTitle(), "SolutionExplanationTokenGolf", List.of()))));

        assertSingleMatch(saved, "solutionexplanationtokengolf");
    }

    @Test
    void snippetExplanationMatchIsCaseInsensitive() {
        Article saved = createArticle(draft(
                genericTitle(),
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of(),
                List.of(new SolutionDraft(
                        genericSolutionTitle(),
                        genericSolutionExplanation(),
                        List.of(new SnippetDraft("Java", "int frame = 1;", "PopLocalFrame"))))));

        assertSingleMatch(saved, "poplocalframe");
    }

    @Test
    void tagNameMatchIsCaseInsensitive() {
        Article saved = createArticle(draft(
                genericTitle(),
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of("TagTokenHotel"),
                genericSolutions()));

        assertSingleMatch(saved, "tagtokenhotel");
    }

    @Test
    void articleMatchingInTwoSolutionsSnippetsAndTagsAppearsOnce() {
        Article saved = createArticle(draft(
                genericTitle(),
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of("SharedTokenIndia", "sharedtokenindia-alt"),
                List.of(
                        new SolutionDraft(
                                "SharedTokenIndia first solution",
                                "SharedTokenIndia first explanation",
                                List.of(
                                        new SnippetDraft("Java", "int a = 1;", "SharedTokenIndia snippet one"),
                                        new SnippetDraft("Java", "int b = 2;", "SharedTokenIndia snippet two"))),
                        new SolutionDraft(
                                "SharedTokenIndia second solution",
                                "SharedTokenIndia second explanation",
                                List.of(new SnippetDraft("SQL", "SELECT 1;", "SharedTokenIndia snippet three"))))));

        List<ArticleSummary> results = search("sharedtokenindia");

        assertEquals(1, results.size());
        assertEquals(saved.id(), results.getFirst().id());
    }

    @Test
    void percentSignIsMatchedLiterally() {
        Article literal = createArticle(draft(
                "100% CPU spike",
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of(),
                genericSolutions()));
        createArticle(draft(
                "1000 CPU spike",
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of(),
                genericSolutions()));

        List<ArticleSummary> results = search("100%");

        assertEquals(1, results.size());
        assertEquals(literal.id(), results.getFirst().id());
        assertEquals("100% CPU spike", results.getFirst().title());
    }

    @Test
    void underscoreIsMatchedLiterally() {
        Article literal = createArticle(draft(
                "foo_bar failure",
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of(),
                genericSolutions()));
        createArticle(draft(
                "fooxbar failure",
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of(),
                genericSolutions()));

        List<ArticleSummary> results = search("foo_bar");

        assertEquals(1, results.size());
        assertEquals(literal.id(), results.getFirst().id());
        assertEquals("foo_bar failure", results.getFirst().title());
    }

    @Test
    void backslashIsMatchedLiterally() {
        Article literal = createArticle(draft(
                "path a\\b missing",
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of(),
                genericSolutions()));
        createArticle(draft(
                "path ab missing",
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of(),
                genericSolutions()));

        List<ArticleSummary> results = search("a\\b");

        assertEquals(1, results.size());
        assertEquals(literal.id(), results.getFirst().id());
        assertEquals("path a\\b missing", results.getFirst().title());
    }

    @Test
    void snippetCodeTextAloneDoesNotMatch() {
        createArticle(draft(
                genericTitle(),
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of(),
                List.of(new SolutionDraft(
                        genericSolutionTitle(),
                        genericSolutionExplanation(),
                        List.of(new SnippetDraft("Java", "UniqueCodeTokenJuliet();", "Unrelated snippet note"))))));

        List<ArticleSummary> results = search("uniquecodetokenjuliet");

        assertTrue(results.isEmpty());
    }

    @Test
    void articleWithBlankOptionalFieldsStillMatchesOnTitle() {
        Article saved = createArticle(new ArticleDraft(
                "NullableTitleTokenKilo",
                sql.id(),
                genericProblem(),
                null,
                "   ",
                genericSteps(),
                List.of(),
                List.of(new SolutionDraft(
                        genericSolutionTitle(),
                        genericSolutionExplanation(),
                        List.of(new SnippetDraft("Java", "int x = 1;", null))))));

        assertSingleMatch(saved, "nullabletitletokenkilo");
    }

    @Test
    void unmatchedKeywordReturnsAnEmptyList() {
        createArticle(draft(
                genericTitle(),
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of(),
                genericSolutions()));

        List<ArticleSummary> results = search("no-such-keyword");

        assertTrue(results.isEmpty());
    }

    @Test
    void searchResultCarriesDisplayFieldsAndEmptyRatingPlaceholders() {
        Article saved = createArticle(draft(
                "SummaryTokenLima",
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of(),
                genericSolutions()));

        ArticleSummary result = search("summarytokenlima").getFirst();

        assertEquals(saved.id(), result.id());
        assertEquals("SummaryTokenLima", result.title());
        assertEquals("SQL", result.technology());
        assertEquals(VerificationStatus.UNVERIFIED, result.status());
        assertTrue(result.averageRating().isEmpty());
        assertEquals(0, result.ratingCount());
        assertEquals(0, result.encounterCount());
    }

    @Test
    void blankKeywordIsRejected() {
        ValidationException exception = assertThrows(
                ValidationException.class, () -> searchService.search(developer, keywordCriteria("  ")));

        assertEquals(SearchService.EMPTY_CRITERIA_MESSAGE, exception.getMessage());
    }

    @Test
    void emptyKeywordWithTechnologyReturnsOnlyMatchingCategory() {
        createArticle(draft(
                "SQL category article",
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of(),
                genericSolutions()));
        Article embeddedArticle = createArticle(draftFor(
                embedded,
                "Embedded category article",
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of(),
                genericSolutions()));

        List<ArticleSummary> results =
                searchService.search(developer, new SearchCriteria(null, embedded.id(), null, null));

        assertEquals(1, results.size());
        assertEquals(embeddedArticle.id(), results.getFirst().id());
        assertEquals("Embedded", results.getFirst().technology());
    }

    @Test
    void emptyKeywordWithUnnormalizedTagReturnsNormalizedMatches() {
        Article cmakeArticle = createArticle(draft(
                "CMake tagged article",
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of("cmake"),
                genericSolutions()));
        createArticle(draft(
                "Cmakes tagged article",
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of("cmakes"),
                genericSolutions()));

        List<ArticleSummary> results =
                searchService.search(developer, new SearchCriteria(null, null, " CMake ", null));

        assertEquals(1, results.size());
        assertEquals(cmakeArticle.id(), results.getFirst().id());
    }

    @Test
    void emptyKeywordWithStatusVerifiedReturnsOnlyVerifiedArticles() {
        Article verified = createArticle(draft(
                "Verified status article",
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of(),
                genericSolutions()));
        createArticle(draft(
                "Unverified status article",
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of(),
                genericSolutions()));
        markVerified(verified);

        List<ArticleSummary> results = searchService.search(
                developer, new SearchCriteria(null, null, null, VerificationStatus.VERIFIED));

        assertEquals(1, results.size());
        assertEquals(verified.id(), results.getFirst().id());
        assertEquals(VerificationStatus.VERIFIED, results.getFirst().status());
    }

    @Test
    void emptyKeywordWithStatusUnverifiedReturnsOnlyUnverifiedArticles() {
        Article verified = createArticle(draft(
                "Already verified article",
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of(),
                genericSolutions()));
        Article unverified = createArticle(draft(
                "Still unverified article",
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of(),
                genericSolutions()));
        markVerified(verified);

        List<ArticleSummary> results = searchService.search(
                developer, new SearchCriteria(null, null, null, VerificationStatus.UNVERIFIED));

        assertEquals(1, results.size());
        assertEquals(unverified.id(), results.getFirst().id());
        assertEquals(VerificationStatus.UNVERIFIED, results.getFirst().status());
    }

    @Test
    void combinedKeywordTechnologyTagAndVerifiedStatusMatchesIntersectionOnly() {
        Article matching = createArticle(draft(
                "Nightly deadlock in SQL batch",
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of("batch"),
                genericSolutions()));
        markVerified(matching);
        Article wrongTechnology = createArticle(draftFor(
                embedded,
                "Nightly deadlock in Embedded batch",
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of("batch"),
                genericSolutions()));
        markVerified(wrongTechnology);
        Article missingKeyword = createArticle(draft(
                "Nightly SQL batch without the token",
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of("batch"),
                genericSolutions()));
        markVerified(missingKeyword);
        Article missingTag = createArticle(draft(
                "Nightly deadlock in SQL without batch tag",
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of("cmake"),
                genericSolutions()));
        markVerified(missingTag);
        createArticle(draft(
                "Nightly deadlock in SQL batch unverified",
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of("batch"),
                genericSolutions()));

        List<ArticleSummary> results = searchService.search(
                developer,
                new SearchCriteria("deadlock", sql.id(), "batch", VerificationStatus.VERIFIED));

        assertEquals(1, results.size());
        assertEquals(matching.id(), results.getFirst().id());
    }

    @Test
    void keywordWithStatusAnyReturnsVerifiedAndUnverifiedArticles() {
        Article verified = createArticle(draft(
                "Verified deadlock article",
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of(),
                genericSolutions()));
        Article unverified = createArticle(draft(
                "Unverified deadlock article",
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of(),
                genericSolutions()));
        markVerified(verified);

        List<ArticleSummary> results =
                searchService.search(developer, new SearchCriteria("deadlock", null, null, null));

        assertEquals(2, results.size());
        assertEquals(verified.id(), results.get(0).id());
        assertEquals(unverified.id(), results.get(1).id());
        assertEquals(VerificationStatus.VERIFIED, results.get(0).status());
        assertEquals(VerificationStatus.UNVERIFIED, results.get(1).status());
    }

    @Test
    void keywordMatchingOneTagCombinedWithDifferentTagFilterStillMatches() {
        Article saved = createArticle(draft(
                genericTitle(),
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of("batch", "deadlock"),
                genericSolutions()));

        List<ArticleSummary> results =
                searchService.search(developer, new SearchCriteria("deadlock", null, "batch", null));

        assertEquals(1, results.size());
        assertEquals(saved.id(), results.getFirst().id());
    }

    @Test
    void nonMatchingFilterCombinationReturnsEmptyList() {
        createArticle(draft(
                "SQL deadlock article",
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of("batch"),
                genericSolutions()));

        List<ArticleSummary> results = searchService.search(
                developer, new SearchCriteria("deadlock", embedded.id(), "batch", null));

        assertTrue(results.isEmpty());
    }

    @Test
    void searchIncludesRatingAverageAndCountWithoutCartesianMultiplication() {
        Article saved = createArticle(draft(
                genericTitle(),
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of("deadlock", "locking"),
                List.of(
                        new SolutionDraft(
                                "First solution",
                                "First explanation",
                                List.of(new SnippetDraft("Java", "int a = 1;", "First snippet"))),
                        new SolutionDraft(
                                "Second solution",
                                "Second explanation",
                                List.of(new SnippetDraft("SQL", "SELECT 1;", "Second snippet"))))));
        LocalDateTime ratedAt = LocalDateTime.of(2026, 12, 21, 11, 0);
        ratings.saveOrUpdate(new Rating(0, saved.id(), bob, 4, ratedAt));
        ratings.saveOrUpdate(new Rating(0, saved.id(), rita, 5, ratedAt));

        ArticleSummary result = search(genericTitle().toLowerCase()).getFirst();

        assertEquals(saved.id(), result.id());
        assertEquals(2, result.ratingCount());
        assertEquals(Optional.of(4.5), result.averageRating());
    }

    @Test
    void searchIncludesEncounterCountWithoutCartesianMultiplication() {
        Article saved = createArticle(draft(
                genericTitle(),
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of("deadlock", "locking"),
                List.of(
                        new SolutionDraft(
                                "First solution",
                                "First explanation",
                                List.of(new SnippetDraft("Java", "int a = 1;", "First snippet"))),
                        new SolutionDraft(
                                "Second solution",
                                "Second explanation",
                                List.of(new SnippetDraft("SQL", "SELECT 1;", "Second snippet"))))));
        LocalDateTime ratedAt = LocalDateTime.of(2026, 12, 21, 11, 0);
        ratings.saveOrUpdate(new Rating(0, saved.id(), bob, 4, ratedAt));
        ratings.saveOrUpdate(new Rating(0, saved.id(), rita, 5, ratedAt));
        LocalDate encounteredOn = LocalDate.of(2026, 12, 21);
        encounters.addIfAbsent(new Encounter(0, saved.id(), bob, encounteredOn));
        encounters.addIfAbsent(new Encounter(0, saved.id(), rita, encounteredOn));

        ArticleSummary result = search(genericTitle().toLowerCase()).getFirst();

        assertEquals(saved.id(), result.id());
        assertEquals(2, result.ratingCount());
        assertEquals(Optional.of(4.5), result.averageRating());
        assertEquals(2, result.encounterCount());
    }

    @Test
    void unratedArticleInSearchHasNullAverageAndZeroCount() {
        Article saved = createArticle(draft(
                "UnratedTokenMike",
                genericProblem(),
                genericEnvironment(),
                genericRootCause(),
                genericSteps(),
                List.of(),
                genericSolutions()));

        ArticleSummary result = search("unratedtokenmike").getFirst();

        assertEquals(saved.id(), result.id());
        assertTrue(result.averageRating().isEmpty());
        assertEquals(0, result.ratingCount());
    }

    @Test
    void adminSearchIsRejected() {
        AuthorizationException exception = assertThrows(
                AuthorizationException.class,
                () -> searchService.search(admin, keywordCriteria("deadlock")));

        assertEquals(AccessPolicy.AUTHOR_PERMISSION_REQUIRED, exception.getMessage());
    }

    private void assertSingleMatch(Article saved, String keyword) {
        List<ArticleSummary> results = search(keyword);

        assertEquals(1, results.size());
        assertEquals(saved.id(), results.getFirst().id());
        assertEquals(saved.title(), results.getFirst().title());
        assertEquals("SQL", results.getFirst().technology());
        assertEquals(VerificationStatus.UNVERIFIED, results.getFirst().status());
    }

    private List<ArticleSummary> search(String keyword) {
        return searchService.search(developer, keywordCriteria(keyword));
    }

    private Article createArticle(ArticleDraft draft) {
        return articleService.createArticle(developer, draft);
    }

    private ArticleDraft draft(
            String title,
            String problem,
            String environment,
            String rootCause,
            String steps,
            List<String> tags,
            List<SolutionDraft> solutions) {
        return draftFor(sql, title, problem, environment, rootCause, steps, tags, solutions);
    }

    private ArticleDraft draftFor(
            Category category,
            String title,
            String problem,
            String environment,
            String rootCause,
            String steps,
            List<String> tags,
            List<SolutionDraft> solutions) {
        return new ArticleDraft(
                title, category.id(), problem, environment, rootCause, steps, tags, solutions);
    }

    private void markVerified(Article article) {
        articles.updateVerificationStatus(article.id(), VerificationStatus.VERIFIED);
    }

    private static SearchCriteria keywordCriteria(String keyword) {
        return new SearchCriteria(keyword, null, null, null);
    }

    private static List<SolutionDraft> genericSolutions() {
        return List.of(new SolutionDraft(genericSolutionTitle(), genericSolutionExplanation(), List.of()));
    }

    private static String genericTitle() {
        return "Generic article title";
    }

    private static String genericProblem() {
        return "Generic problem description.";
    }

    private static String genericEnvironment() {
        return "Generic environment";
    }

    private static String genericRootCause() {
        return "Generic root cause";
    }

    private static String genericSteps() {
        return "Generic troubleshooting steps.";
    }

    private static String genericSolutionTitle() {
        return "Generic solution title";
    }

    private static String genericSolutionExplanation() {
        return "Generic solution explanation.";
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
