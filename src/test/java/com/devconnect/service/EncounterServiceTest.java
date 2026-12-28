package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.Category;
import com.devconnect.domain.CodeSnippet;
import com.devconnect.domain.Encounter;
import com.devconnect.domain.Role;
import com.devconnect.domain.Solution;
import com.devconnect.domain.Tag;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.AdminArticleItem;
import com.devconnect.dto.ArticleDraft;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.dto.AuthoredArticleItem;
import com.devconnect.dto.ReviewQueueItem;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.ArticleRepository;
import com.devconnect.repository.EncounterRepository;
import com.devconnect.service.ArticleCreationFixtures.WiredArticles;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EncounterServiceTest {

    private static final int MISSING_ARTICLE_ID = 999;
    private static final LocalDate FIRST_DAY = LocalDate.of(2026, 12, 21);

    private WiredArticles wired;
    private MutableClock clock;
    private EncounterService encounterService;
    private User developer;
    private User reviewer;
    private User bob;
    private User admin;

    @BeforeEach
    void setUp() {
        wired = ArticleCreationFixtures.wiredArticles();
        clock = new MutableClock(FIRST_DAY);
        encounterService = new EncounterService(new AccessPolicy(), wired.articles, wired.encounters, clock);
        developer = ArticleCreationFixtures.user(1, "alice", Role.DEVELOPER);
        reviewer = ArticleCreationFixtures.user(2, "rita", Role.REVIEWER);
        bob = ArticleCreationFixtures.user(4, "bob", Role.DEVELOPER);
        admin = ArticleCreationFixtures.user(3, "ada", Role.ADMIN);
    }

    @Test
    void developerLogsEncounterAndReturnsTrue() {
        Article saved = createArticle(developer);

        boolean added = encounterService.logEncounter(saved.id(), bob);

        assertTrue(added);
        assertEquals(1, wired.encounters.countFor(saved.id()));
    }

    @Test
    void reviewerLogsEncounterAndReturnsTrue() {
        Article saved = createArticle(developer);

        boolean added = encounterService.logEncounter(saved.id(), reviewer);

        assertTrue(added);
        assertEquals(1, wired.encounters.countFor(saved.id()));
    }

    @Test
    void secondLogSameDayReturnsFalseAndLeavesCountUnchanged() {
        Article saved = createArticle(developer);
        encounterService.logEncounter(saved.id(), bob);

        boolean added = encounterService.logEncounter(saved.id(), bob);

        assertFalse(added);
        assertEquals(1, wired.encounters.countFor(saved.id()));
    }

    @Test
    void nextDayLogReturnsTrueAndIncrementsCount() {
        Article saved = createArticle(developer);
        encounterService.logEncounter(saved.id(), bob);
        clock.advanceOneDay();

        boolean added = encounterService.logEncounter(saved.id(), bob);

        assertTrue(added);
        assertEquals(2, wired.encounters.countFor(saved.id()));
    }

    @Test
    void authorIsAllowedToLogEncounterOnOwnArticle() {
        Article saved = createArticle(developer);

        boolean added = encounterService.logEncounter(saved.id(), developer);

        assertTrue(added);
        assertEquals(1, wired.encounters.countFor(saved.id()));
    }

    @Test
    void unknownArticleThrowsNotFound() {
        NotFoundException exception = assertThrows(
                NotFoundException.class, () -> encounterService.logEncounter(MISSING_ARTICLE_ID, bob));

        assertEquals("Article 999 was not found.", exception.getMessage());
    }

    @Test
    void adminCannotLogEncounterBeforeAnyRepositoryCall() {
        RejectingArticleRepository articles = new RejectingArticleRepository();
        RejectingEncounterRepository encounters = new RejectingEncounterRepository();
        EncounterService rejectingService =
                new EncounterService(new AccessPolicy(), articles, encounters, clock);

        AuthorizationException exception =
                assertThrows(AuthorizationException.class, () -> rejectingService.logEncounter(1, admin));

        assertEquals("Developer or reviewer permission is required.", exception.getMessage());
        assertEquals(0, articles.callCount());
        assertEquals(0, encounters.callCount());
    }

    @Test
    void nullActorCannotLogEncounterBeforeAnyRepositoryCall() {
        RejectingArticleRepository articles = new RejectingArticleRepository();
        RejectingEncounterRepository encounters = new RejectingEncounterRepository();
        EncounterService rejectingService =
                new EncounterService(new AccessPolicy(), articles, encounters, clock);

        ValidationException exception =
                assertThrows(ValidationException.class, () -> rejectingService.logEncounter(1, null));

        assertEquals("User is required.", exception.getMessage());
        assertEquals(0, articles.callCount());
        assertEquals(0, encounters.callCount());
    }

    @Test
    void frequentProblemsExcludesZeroCountAndOrdersByCountDescThenTitleAsc() {
        Article top = createNamed(developer, wired.sql.id(), "Nightly batch deadlock");
        Article beta = createNamed(developer, wired.sql.id(), "beta leak");
        Article alpha = createNamed(developer, wired.sql.id(), "Alpha deadlock");
        createNamed(developer, wired.sql.id(), "Unused article");
        encounterService.logEncounter(top.id(), developer);
        encounterService.logEncounter(top.id(), reviewer);
        encounterService.logEncounter(top.id(), bob);
        encounterService.logEncounter(beta.id(), bob);
        encounterService.logEncounter(alpha.id(), bob);

        List<ArticleSummary> frequent = encounterService.getFrequentProblems(developer, Optional.empty());

        assertEquals(3, frequent.size());
        assertEquals(
                List.of("Nightly batch deadlock", "Alpha deadlock", "beta leak"),
                frequent.stream().map(ArticleSummary::title).toList());
        assertEquals(3, frequent.getFirst().encounterCount());
        assertEquals(1, frequent.get(1).encounterCount());
        assertEquals(1, frequent.get(2).encounterCount());
    }

    @Test
    void frequentProblemsInCategoryReturnsOnlyMatchingCategory() {
        Category java = wired.categories.save(new Category(0, "Java"));
        Article sqlArticle = createNamed(developer, wired.sql.id(), "SQL deadlock");
        Article javaArticle = createNamed(developer, java.id(), "Java leak");
        encounterService.logEncounter(sqlArticle.id(), bob);
        encounterService.logEncounter(javaArticle.id(), bob);

        List<ArticleSummary> frequent =
                encounterService.getFrequentProblems(developer, Optional.of(wired.sql.id()));

        assertEquals(1, frequent.size());
        assertEquals("SQL deadlock", frequent.getFirst().title());
        assertEquals("SQL", frequent.getFirst().technology());
    }

    @Test
    void frequentProblemsReturnsEmptyListWhenNoEncountersExist() {
        createArticle(developer);

        List<ArticleSummary> frequent = encounterService.getFrequentProblems(developer, Optional.empty());

        assertEquals(List.of(), frequent);
    }

    @Test
    void nullCategoryFilterIsRejectedBeforeRepositoryCall() {
        RejectingArticleRepository articles = new RejectingArticleRepository();
        RejectingEncounterRepository encounters = new RejectingEncounterRepository();
        EncounterService rejectingService =
                new EncounterService(new AccessPolicy(), articles, encounters, clock);

        ValidationException exception = assertThrows(
                ValidationException.class, () -> rejectingService.getFrequentProblems(developer, null));

        assertEquals(EncounterService.CATEGORY_FILTER_REQUIRED, exception.getMessage());
        assertEquals(0, articles.callCount());
        assertEquals(0, encounters.callCount());
    }

    @Test
    void adminCannotViewFrequentProblemsBeforeAnyRepositoryCall() {
        RejectingArticleRepository articles = new RejectingArticleRepository();
        RejectingEncounterRepository encounters = new RejectingEncounterRepository();
        EncounterService rejectingService =
                new EncounterService(new AccessPolicy(), articles, encounters, clock);

        AuthorizationException exception = assertThrows(
                AuthorizationException.class,
                () -> rejectingService.getFrequentProblems(admin, Optional.empty()));

        assertEquals(AccessPolicy.AUTHOR_PERMISSION_REQUIRED, exception.getMessage());
        assertEquals(0, articles.callCount());
        assertEquals(0, encounters.callCount());
    }

    @Test
    void nullActorCannotViewFrequentProblemsBeforeAnyRepositoryCall() {
        RejectingArticleRepository articles = new RejectingArticleRepository();
        RejectingEncounterRepository encounters = new RejectingEncounterRepository();
        EncounterService rejectingService =
                new EncounterService(new AccessPolicy(), articles, encounters, clock);

        ValidationException exception = assertThrows(
                ValidationException.class, () -> rejectingService.getFrequentProblems(null, Optional.empty()));

        assertEquals(AccessPolicy.USER_REQUIRED, exception.getMessage());
        assertEquals(0, articles.callCount());
        assertEquals(0, encounters.callCount());
    }

    private Article createArticle(User author) {
        ArticleDraft draft = ArticleCreationFixtures.completeDraft(wired.sql.id());
        return wired.service.createArticle(author, draft);
    }

    private Article createNamed(User author, int categoryId, String title) {
        ArticleDraft draft = ArticleCreationFixtures.completeDraft(categoryId);
        return wired.service.createArticle(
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

    private static final class RejectingArticleRepository implements ArticleRepository {

        private int calls;

        int callCount() {
            return calls;
        }

        private void reject() {
            calls++;
            throw new AssertionError("Article repository must not be called.");
        }

        @Override
        public int insert(Article article) {
            reject();
            return 0;
        }

        @Override
        public Optional<Article> findById(int articleId) {
            reject();
            return Optional.empty();
        }

        @Override
        public void updateContent(Article article) {
            reject();
        }

        @Override
        public Solution addSolution(int articleId, Solution solution) {
            reject();
            return solution;
        }

        @Override
        public CodeSnippet addSnippet(int solutionId, CodeSnippet snippet) {
            reject();
            return snippet;
        }

        @Override
        public void updateSolution(Solution solution) {
            reject();
        }

        @Override
        public void addTag(int articleId, Tag tag) {
            reject();
        }

        @Override
        public List<AuthoredArticleItem> findByAuthor(int authorId) {
            reject();
            return List.of();
        }

        @Override
        public List<AdminArticleItem> findAll() {
            reject();
            return List.of();
        }

        @Override
        public List<ReviewQueueItem> findUnverified(int reviewerId) {
            reject();
            return List.of();
        }

        @Override
        public void updateVerificationStatus(int articleId, VerificationStatus status) {
            reject();
        }
    }

    private static final class RejectingEncounterRepository implements EncounterRepository {

        private int calls;

        int callCount() {
            return calls;
        }

        private void reject() {
            calls++;
            throw new AssertionError("Encounter repository must not be called.");
        }

        @Override
        public boolean addIfAbsent(Encounter encounter) {
            reject();
            return false;
        }

        @Override
        public int countFor(int articleId) {
            reject();
            return 0;
        }

        @Override
        public List<ArticleSummary> frequentProblems() {
            reject();
            return List.of();
        }

        @Override
        public List<ArticleSummary> frequentProblemsInCategory(int categoryId) {
            reject();
            return List.of();
        }
    }
}
