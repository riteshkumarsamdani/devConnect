package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.Category;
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
import com.devconnect.repository.sqlite.SqliteVerificationRepository;
import java.nio.file.Path;
import java.util.List;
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
    private User developer;
    private User admin;
    private Category sql;

    @BeforeEach
    void setUp() {
        connectionProvider = new ConnectionProvider(tempDirectory.resolve("search-it.db"));
        new DatabaseInitializer(connectionProvider).initialize();
        SqliteUserRepository users = new SqliteUserRepository(connectionProvider);
        SqliteCategoryRepository categories = new SqliteCategoryRepository(connectionProvider);
        SqliteTagRepository tags = new SqliteTagRepository(connectionProvider);
        SqliteArticleRepository articles = new SqliteArticleRepository(connectionProvider);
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
                transactionManager,
                new ArticleRevisionWriter(
                        articles,
                        articleVersions,
                        new SqliteContributorRepository(connectionProvider),
                        transactionManager));
        searchService = new SearchService(new AccessPolicy(), new SqliteSearchRepository(connectionProvider));
        developer = users.save(unsavedUser("alice", Role.DEVELOPER));
        admin = users.save(unsavedUser("ada", Role.ADMIN));
        sql = categories.findByName("SQL").orElseThrow();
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
        assertNull(result.averageRating());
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
    void filterOnlyCriteriaIsRejected() {
        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> searchService.search(developer, new SearchCriteria(null, sql.id(), null, null)));

        assertEquals("Search filters are not supported yet.", exception.getMessage());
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
        return new ArticleDraft(title, sql.id(), problem, environment, rootCause, steps, tags, solutions);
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
