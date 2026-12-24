package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.dto.SearchCriteria;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.SearchRepository;
import com.devconnect.service.AccessPolicy;
import com.devconnect.service.ArticleCreationFixtures;
import com.devconnect.service.SearchService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SearchFlowTest {

    private User developer;
    private User admin;

    @BeforeEach
    void setUp() {
        developer = ArticleCreationFixtures.user(1, "alice", Role.DEVELOPER);
        admin = ArticleCreationFixtures.user(3, "ada", Role.ADMIN);
    }

    @Test
    void matchingKeywordPrintsIdentityColumnsAndOmitsRatingPlaceholders() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("deadlock");
        SearchFlow flow = searchFlow(console, new FixedSearchRepository(List.of(sampleMatch())));

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Keyword: "));
        assertTrue(printed.contains(SearchFlow.RESULTS_HEADER));
        assertTrue(printed.contains("1 | Nightly batch deadlock | SQL | UNVERIFIED"));
        assertFalse(printed.contains("Rating"));
        assertFalse(printed.contains("Encounter"));
        assertFalse(printed.contains("0.0"));
        assertFalse(printed.contains("No ratings yet"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void blankKeywordPrintsTheEmptyCriteriaMessageWithoutAStackTrace() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("   ");
        SearchFlow flow = searchFlow(console, new FailOnSearchRepository());

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Enter a keyword or choose a filter"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void unmatchedKeywordPrintsNoArticlesFound() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("missing-token");
        SearchFlow flow = searchFlow(console, new FixedSearchRepository(List.of()));

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(SearchFlow.NO_RESULTS_MESSAGE));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void authorizationFailurePrintsTheMessageWithoutAStackTrace() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("deadlock");
        SearchFlow flow = searchFlow(console, new FailOnSearchRepository());

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Developer or reviewer permission is required."));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void validationFailurePrintsTheMessageWithoutAStackTrace() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("deadlock");
        SearchFlow flow = searchFlow(console, new ThrowingSearchRepository(
                new ValidationException("Search filters are not supported yet.")));

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Search filters are not supported yet."));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    private static SearchFlow searchFlow(ScriptedConsoleIO console, SearchRepository searches) {
        return new SearchFlow(console, new SearchService(new AccessPolicy(), searches));
    }

    private static ArticleSummary sampleMatch() {
        return new ArticleSummary(1, "Nightly batch deadlock", "SQL", VerificationStatus.UNVERIFIED, null, 0, 0);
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
}
