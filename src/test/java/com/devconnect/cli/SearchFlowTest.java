package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Category;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.dto.SearchCriteria;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.SearchRepository;
import com.devconnect.repository.memory.InMemoryCategoryRepository;
import com.devconnect.service.AccessPolicy;
import com.devconnect.service.ArticleCreationFixtures;
import com.devconnect.service.CategoryService;
import com.devconnect.service.SearchService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SearchFlowTest {

    private User developer;
    private User admin;
    private InMemoryCategoryRepository categories;
    private Category sql;

    @BeforeEach
    void setUp() {
        developer = ArticleCreationFixtures.user(1, "alice", Role.DEVELOPER);
        admin = ArticleCreationFixtures.user(3, "ada", Role.ADMIN);
        categories = new InMemoryCategoryRepository();
        sql = categories.save(new Category(0, "SQL"));
        categories.save(new Category(0, "Embedded"));
    }

    @Test
    void matchingKeywordPrintsIdentityColumnsAndBlankUnratedAverage() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("deadlock", "", "", "", "");
        SearchFlow flow = searchFlow(console, new FixedSearchRepository(List.of(sampleMatch())));

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Keyword: "));
        assertTrue(printed.contains(
                "ID | Title                  | Technology | Status     | Avg rating | Ratings | Encounters"));
        assertTrue(printed.contains(
                "1  | Nightly batch deadlock | SQL        | UNVERIFIED |            | 0       | 0"));
        assertFalse(printed.contains("0.0"));
        assertFalse(printed.contains("No ratings yet"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void ratedSearchResultPrintsAverageAndRatingCount() {
        ArticleSummary rated = new ArticleSummary(
                1, "Nightly batch deadlock", "SQL", VerificationStatus.UNVERIFIED, Optional.of(4.5), 2, 0);
        ScriptedConsoleIO console = new ScriptedConsoleIO("deadlock", "", "", "", "");
        SearchFlow flow = searchFlow(console, new FixedSearchRepository(List.of(rated)));

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(
                "1  | Nightly batch deadlock | SQL        | UNVERIFIED | 4.5        | 2       | 0"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void searchResultPrintsEncounterCount() {
        ArticleSummary encountered = new ArticleSummary(
                1, "Nightly batch deadlock", "SQL", VerificationStatus.UNVERIFIED, Optional.of(4.5), 2, 3);
        ScriptedConsoleIO console = new ScriptedConsoleIO("deadlock", "", "", "", "");
        SearchFlow flow = searchFlow(console, new FixedSearchRepository(List.of(encountered)));

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(
                "ID | Title                  | Technology | Status     | Avg rating | Ratings | Encounters"));
        assertTrue(printed.contains(
                "1  | Nightly batch deadlock | SQL        | UNVERIFIED | 4.5        | 2       | 3"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void blankKeywordPrintsTheEmptyCriteriaMessageWithoutAStackTrace() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("   ", "", "", "");
        SearchFlow flow = searchFlow(console, new FailOnSearchRepository());

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Enter a keyword or choose a filter"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void unmatchedKeywordPrintsNoArticlesFound() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("missing-token", "", "", "");
        SearchFlow flow = searchFlow(console, new FixedSearchRepository(List.of()));

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(SearchFlow.NO_RESULTS_MESSAGE));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void authorizationFailurePrintsTheMessageWithoutAStackTrace() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("deadlock", "", "", "");
        SearchFlow flow = searchFlow(console, new FailOnSearchRepository());

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Developer or reviewer permission is required."));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void validationFailurePrintsTheMessageWithoutAStackTrace() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("deadlock", "", "", "");
        SearchFlow flow = searchFlow(console, new ThrowingSearchRepository(
                new ValidationException("Enter a keyword or choose a filter")));

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Enter a keyword or choose a filter"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void technologyFilterOnlyBuildsCategoryCriteria() {
        RecordingSearchRepository searches = new RecordingSearchRepository();
        ScriptedConsoleIO console = new ScriptedConsoleIO("", choiceFor(sql), "", "");
        SearchFlow flow = searchFlow(console, searches);

        flow.run(developer);

        SearchCriteria criteria = searches.lastCriteria();
        assertTrue(criteria.keyword().isBlank());
        assertEquals(sql.id(), criteria.categoryId());
        assertTrue(criteria.tag().isBlank());
        assertNull(criteria.status());
    }

    @Test
    void tagFilterOnlyBuildsTagCriteria() {
        RecordingSearchRepository searches = new RecordingSearchRepository();
        ScriptedConsoleIO console = new ScriptedConsoleIO("", "", "batch", "");
        SearchFlow flow = searchFlow(console, searches);

        flow.run(developer);

        SearchCriteria criteria = searches.lastCriteria();
        assertTrue(criteria.keyword().isBlank());
        assertNull(criteria.categoryId());
        assertEquals("batch", criteria.tag());
        assertNull(criteria.status());
    }

    @Test
    void verifiedStatusSelectionMapsToVerified() {
        RecordingSearchRepository searches = new RecordingSearchRepository();
        ScriptedConsoleIO console = new ScriptedConsoleIO("deadlock", "", "", "2");
        SearchFlow flow = searchFlow(console, searches);

        flow.run(developer);

        assertEquals(VerificationStatus.VERIFIED, searches.lastCriteria().status());
    }

    @Test
    void unverifiedStatusSelectionMapsToUnverified() {
        RecordingSearchRepository searches = new RecordingSearchRepository();
        ScriptedConsoleIO console = new ScriptedConsoleIO("deadlock", "", "", "3");
        SearchFlow flow = searchFlow(console, searches);

        flow.run(developer);

        assertEquals(VerificationStatus.UNVERIFIED, searches.lastCriteria().status());
    }

    @Test
    void anyStatusSelectionMapsToNull() {
        RecordingSearchRepository searches = new RecordingSearchRepository();
        ScriptedConsoleIO console = new ScriptedConsoleIO("deadlock", "", "", "1");
        SearchFlow flow = searchFlow(console, searches);

        flow.run(developer);

        assertNull(searches.lastCriteria().status());
    }

    @Test
    void combinedKeywordAndAllFiltersPassExpectedCriteria() {
        RecordingSearchRepository searches = new RecordingSearchRepository();
        ScriptedConsoleIO console = new ScriptedConsoleIO("deadlock", choiceFor(sql), "batch", "2");
        SearchFlow flow = searchFlow(console, searches);

        flow.run(developer);

        SearchCriteria criteria = searches.lastCriteria();
        assertEquals("deadlock", criteria.keyword());
        assertEquals(sql.id(), criteria.categoryId());
        assertEquals("batch", criteria.tag());
        assertEquals(VerificationStatus.VERIFIED, criteria.status());
    }

    @Test
    void invalidTechnologyChoiceRepromptsBeforeSearching() {
        RecordingSearchRepository searches = new RecordingSearchRepository();
        ScriptedConsoleIO console = new ScriptedConsoleIO("deadlock", "abc", "99", "1", "", "");
        SearchFlow flow = searchFlow(console, searches);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(SearchFlow.INVALID_NUMBER_MESSAGE));
        assertTrue(printed.contains(SearchFlow.INVALID_OPTION_MESSAGE));
        assertEquals(categories.findAll().getFirst().id(), searches.lastCriteria().categoryId());
        assertTrue(searches.wasCalled());
    }

    @Test
    void invalidStatusChoiceRepromptsBeforeSearching() {
        RecordingSearchRepository searches = new RecordingSearchRepository();
        ScriptedConsoleIO console = new ScriptedConsoleIO("deadlock", "", "", "abc", "9", "2");
        SearchFlow flow = searchFlow(console, searches);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(SearchFlow.INVALID_NUMBER_MESSAGE));
        assertTrue(printed.contains(SearchFlow.INVALID_OPTION_MESSAGE));
        assertEquals(VerificationStatus.VERIFIED, searches.lastCriteria().status());
        assertTrue(searches.wasCalled());
    }

    @Test
    void blankArticleIdAfterResultsReturnsWithoutOpening() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("deadlock", "", "", "", "");
        SearchFlow flow = searchFlow(console, new FixedSearchRepository(List.of(sampleMatch())));

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(ListedIdPrompt.OPEN_ARTICLE_PROMPT));
        assertFalse(printed.contains("Article actions"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void nonNumericAndUnlistedArticleIdsRepromptBeforeOpening() {
        ArticleCreationFixtures.WiredArticles wired = ArticleCreationFixtures.wiredArticles();
        ArticleSummary match = sampleMatch();
        ScriptedConsoleIO console = new ScriptedConsoleIO("deadlock", "", "", "", "abc", "99", "");
        SearchFlow flow = searchFlow(console, new FixedSearchRepository(List.of(match)), wired);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(SearchFlow.INVALID_NUMBER_MESSAGE));
        assertTrue(printed.contains(ListedIdPrompt.INVALID_LISTED_ARTICLE));
        assertFalse(printed.contains("Article actions"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void listedArticleIdOpensTheArticleDirectly() {
        ArticleCreationFixtures.WiredArticles wired = ArticleCreationFixtures.wiredArticles();
        com.devconnect.domain.Article saved = wired.service.createArticle(
                developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));
        ArticleSummary match = new ArticleSummary(
                saved.id(),
                saved.title(),
                saved.category().name(),
                saved.status(),
                Optional.empty(),
                0,
                0);
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                "deadlock", "", "", "", String.valueOf(saved.id()), "5");
        SearchFlow flow = searchFlow(console, new FixedSearchRepository(List.of(match)), wired);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Article #" + saved.id() + ": " + saved.title()));
        assertTrue(printed.contains("Article actions"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    private SearchFlow searchFlow(ScriptedConsoleIO console, SearchRepository searches) {
        return searchFlow(console, searches, ArticleCreationFixtures.wiredArticles());
    }

    private SearchFlow searchFlow(
            ScriptedConsoleIO console,
            SearchRepository searches,
            ArticleCreationFixtures.WiredArticles wired) {
        OpenArticleFlow openArticleFlow = new OpenArticleFlow(
                console,
                wired.service,
                new ArticleView(),
                new EditArticleFlow(console, wired.service),
                new VersionHistoryFlow(console, wired.service),
                wired.ratingService,
                wired.encounterService);
        return new SearchFlow(
                console,
                new SearchService(new AccessPolicy(), searches),
                new CategoryService(new AccessPolicy(), categories),
                openArticleFlow);
    }

    private String choiceFor(Category category) {
        List<Category> listed = categories.findAll();
        for (int index = 0; index < listed.size(); index++) {
            if (listed.get(index).id() == category.id()) {
                return String.valueOf(index + 1);
            }
        }
        throw new AssertionError("Category was not listed: " + category.name());
    }

    private static ArticleSummary sampleMatch() {
        return new ArticleSummary(
                1, "Nightly batch deadlock", "SQL", VerificationStatus.UNVERIFIED, Optional.empty(), 0, 0);
    }

    private static final class FixedSearchRepository implements SearchRepository {

        private final List<ArticleSummary> results;

        private FixedSearchRepository(List<ArticleSummary> results) {
            this.results = results;
        }

        @Override
        public List<ArticleSummary> search(SearchCriteria criteria) {
            return results;
        }
    }

    private static final class FailOnSearchRepository implements SearchRepository {

        @Override
        public List<ArticleSummary> search(SearchCriteria criteria) {
            throw new AssertionError("Search repository should not be queried.");
        }
    }

    private static final class ThrowingSearchRepository implements SearchRepository {

        private final RuntimeException failure;

        private ThrowingSearchRepository(RuntimeException failure) {
            this.failure = failure;
        }

        @Override
        public List<ArticleSummary> search(SearchCriteria criteria) {
            throw failure;
        }
    }

    @Test
    void cancelAtTheKeywordPromptPrintsCancelledAndDoesNotSearch() {
        RecordingSearchRepository searches = new RecordingSearchRepository();
        ScriptedConsoleIO console = new ScriptedConsoleIO("/cancel");
        SearchFlow flow = searchFlow(console, searches);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(InputCancel.FLOW_CANCEL_HINT));
        assertTrue(printed.contains(InputCancel.CANCELLED_MESSAGE));
        assertFalse(searches.wasCalled());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    private static final class RecordingSearchRepository implements SearchRepository {

        private SearchCriteria lastCriteria;
        private boolean called;

        @Override
        public List<ArticleSummary> search(SearchCriteria criteria) {
            called = true;
            lastCriteria = criteria;
            return List.of();
        }

        private SearchCriteria lastCriteria() {
            return lastCriteria;
        }

        private boolean wasCalled() {
            return called;
        }
    }
}
