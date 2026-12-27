package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.dto.SearchCriteria;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.SearchRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SearchServiceTest {

    private User developer;
    private User reviewer;
    private User admin;

    @BeforeEach
    void setUp() {
        developer = ArticleCreationFixtures.user(1, "alice", Role.DEVELOPER);
        reviewer = ArticleCreationFixtures.user(2, "rita", Role.REVIEWER);
        admin = ArticleCreationFixtures.user(3, "ada", Role.ADMIN);
    }

    @Test
    void developerKeywordSearchDelegatesToTheRepository() {
        RecordingSearchRepository searches = new RecordingSearchRepository(List.of(sampleMatch()));
        SearchService searchService = new SearchService(new AccessPolicy(), searches);
        SearchCriteria criteria = keywordCriteria("deadlock");

        List<ArticleSummary> results = searchService.search(developer, criteria);

        assertEquals(List.of(sampleMatch()), results);
        assertEquals(criteria, searches.lastCriteria());
        assertTrue(searches.wasCalled());
    }

    @Test
    void reviewerKeywordSearchDelegatesToTheRepository() {
        RecordingSearchRepository searches = new RecordingSearchRepository(List.of(sampleMatch()));
        SearchService searchService = new SearchService(new AccessPolicy(), searches);
        SearchCriteria criteria = keywordCriteria("deadlock");

        List<ArticleSummary> results = searchService.search(reviewer, criteria);

        assertEquals(List.of(sampleMatch()), results);
        assertEquals(criteria, searches.lastCriteria());
        assertTrue(searches.wasCalled());
    }

    @Test
    void nullCriteriaIsRejectedWithoutQueryingTheRepository() {
        FailOnSearchRepository searches = new FailOnSearchRepository();
        SearchService searchService = new SearchService(new AccessPolicy(), searches);

        ValidationException exception =
                assertThrows(ValidationException.class, () -> searchService.search(developer, null));

        assertEquals(SearchService.EMPTY_CRITERIA_MESSAGE, exception.getMessage());
        assertFalse(searches.wasCalled());
    }

    @Test
    void emptyCriteriaIsRejectedWithoutQueryingTheRepository() {
        FailOnSearchRepository searches = new FailOnSearchRepository();
        SearchService searchService = new SearchService(new AccessPolicy(), searches);
        SearchCriteria criteria = new SearchCriteria("  ", null, "", null);

        ValidationException exception =
                assertThrows(ValidationException.class, () -> searchService.search(developer, criteria));

        assertEquals(SearchService.EMPTY_CRITERIA_MESSAGE, exception.getMessage());
        assertFalse(searches.wasCalled());
    }

    @Test
    void blankKeywordIsRejectedWithoutQueryingTheRepository() {
        FailOnSearchRepository searches = new FailOnSearchRepository();
        SearchService searchService = new SearchService(new AccessPolicy(), searches);

        ValidationException exception = assertThrows(
                ValidationException.class, () -> searchService.search(developer, keywordCriteria("   ")));

        assertEquals(SearchService.EMPTY_CRITERIA_MESSAGE, exception.getMessage());
        assertFalse(searches.wasCalled());
    }

    @Test
    void filterOnlyCategoryCriteriaDelegatesToRepository() {
        RecordingSearchRepository searches = new RecordingSearchRepository(List.of(sampleMatch()));
        SearchService searchService = new SearchService(new AccessPolicy(), searches);
        SearchCriteria criteria = new SearchCriteria(null, 1, null, null);

        List<ArticleSummary> results = searchService.search(developer, criteria);

        assertEquals(List.of(sampleMatch()), results);
        assertEquals(criteria, searches.lastCriteria());
        assertTrue(searches.wasCalled());
    }

    @Test
    void filterOnlyTagCriteriaDelegatesToRepository() {
        RecordingSearchRepository searches = new RecordingSearchRepository(List.of(sampleMatch()));
        SearchService searchService = new SearchService(new AccessPolicy(), searches);
        SearchCriteria criteria = new SearchCriteria(null, null, "batch", null);

        List<ArticleSummary> results = searchService.search(developer, criteria);

        assertEquals(List.of(sampleMatch()), results);
        assertEquals(criteria, searches.lastCriteria());
        assertTrue(searches.wasCalled());
    }

    @Test
    void filterOnlyStatusCriteriaDelegatesToRepository() {
        RecordingSearchRepository searches = new RecordingSearchRepository(List.of(sampleMatch()));
        SearchService searchService = new SearchService(new AccessPolicy(), searches);
        SearchCriteria criteria = new SearchCriteria(null, null, null, VerificationStatus.VERIFIED);

        List<ArticleSummary> results = searchService.search(developer, criteria);

        assertEquals(List.of(sampleMatch()), results);
        assertEquals(criteria, searches.lastCriteria());
        assertTrue(searches.wasCalled());
    }

    @Test
    void adminIsRejectedWithoutQueryingTheRepository() {
        FailOnSearchRepository searches = new FailOnSearchRepository();
        SearchService searchService = new SearchService(new AccessPolicy(), searches);

        AuthorizationException exception = assertThrows(
                AuthorizationException.class,
                () -> searchService.search(admin, keywordCriteria("deadlock")));

        assertEquals(AccessPolicy.AUTHOR_PERMISSION_REQUIRED, exception.getMessage());
        assertFalse(searches.wasCalled());
    }

    @Test
    void nullActorIsRejectedWithoutQueryingTheRepository() {
        FailOnSearchRepository searches = new FailOnSearchRepository();
        SearchService searchService = new SearchService(new AccessPolicy(), searches);

        ValidationException exception = assertThrows(
                ValidationException.class, () -> searchService.search(null, keywordCriteria("deadlock")));

        assertEquals(AccessPolicy.USER_REQUIRED, exception.getMessage());
        assertFalse(searches.wasCalled());
    }

    private static SearchCriteria keywordCriteria(String keyword) {
        return new SearchCriteria(keyword, null, null, null);
    }

    private static ArticleSummary sampleMatch() {
        return new ArticleSummary(
                1, "Nightly batch deadlock", "SQL", VerificationStatus.UNVERIFIED, Optional.empty(), 0, 0);
    }

    private static final class RecordingSearchRepository implements SearchRepository {

        private final List<ArticleSummary> results;
        private SearchCriteria lastCriteria;
        private boolean called;

        private RecordingSearchRepository(List<ArticleSummary> results) {
            this.results = results;
        }

        @Override
        public List<ArticleSummary> search(SearchCriteria criteria) {
            called = true;
            lastCriteria = criteria;
            return results;
        }

        private SearchCriteria lastCriteria() {
            return lastCriteria;
        }

        private boolean wasCalled() {
            return called;
        }
    }

    private static final class FailOnSearchRepository implements SearchRepository {

        private boolean called;

        @Override
        public List<ArticleSummary> search(SearchCriteria criteria) {
            called = true;
            throw new AssertionError("Search repository should not be queried.");
        }

        private boolean wasCalled() {
            return called;
        }
    }
}
