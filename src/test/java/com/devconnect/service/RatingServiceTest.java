package com.devconnect.service;

import java.time.Clock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.devconnect.domain.Article;
import com.devconnect.domain.CodeSnippet;
import com.devconnect.domain.Rating;
import com.devconnect.domain.Role;
import com.devconnect.domain.Solution;
import com.devconnect.domain.Tag;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.AdminArticleItem;
import com.devconnect.dto.ArticleDraft;
import com.devconnect.dto.AuthoredArticleItem;
import com.devconnect.dto.RatingSummary;
import com.devconnect.dto.ReviewQueueItem;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.ArticleRepository;
import com.devconnect.repository.RatingRepository;
import com.devconnect.service.ArticleCreationFixtures.WiredArticles;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RatingServiceTest {

    private static final int MISSING_ARTICLE_ID = 999;

    private WiredArticles wired;
    private RatingService ratingService;
    private User developer;
    private User reviewer;
    private User bob;
    private User admin;

    @BeforeEach
    void setUp() {
        wired = ArticleCreationFixtures.wiredArticles();
        ratingService = wired.ratingService;
        developer = ArticleCreationFixtures.user(1, "alice", Role.DEVELOPER);
        reviewer = ArticleCreationFixtures.user(2, "rita", Role.REVIEWER);
        bob = ArticleCreationFixtures.user(4, "bob", Role.DEVELOPER);
        admin = ArticleCreationFixtures.user(3, "ada", Role.ADMIN);
    }

    @Test
    void developerRatesAnotherUsersArticleAndReturnsFourPointZeroCountOne() {
        Article saved = createArticle(developer);

        RatingSummary summary = ratingService.rate(saved.id(), bob, 4);

        assertEquals(4.0, summary.averageScore().orElseThrow());
        assertEquals(1, summary.ratingCount());
    }

    @Test
    void reviewerRatesAnotherUsersArticle() {
        Article saved = createArticle(developer);

        RatingSummary summary = ratingService.rate(saved.id(), reviewer, 5);

        assertEquals(5.0, summary.averageScore().orElseThrow());
        assertEquals(1, summary.ratingCount());
    }

    @Test
    void secondRatingBySameUserReplacesFirstAndRecalculatesAverage() {
        Article saved = createArticle(developer);
        ratingService.rate(saved.id(), bob, 4);

        RatingSummary summary = ratingService.rate(saved.id(), bob, 2);

        assertEquals(1, summary.ratingCount());
        assertEquals(2.0, summary.averageScore().orElseThrow());
    }

    @Test
    void ratingsOfFourAndFiveAverageToFourPointFive() {
        Article saved = createArticle(developer);
        ratingService.rate(saved.id(), bob, 4);

        RatingSummary summary = ratingService.rate(saved.id(), reviewer, 5);

        assertEquals(4.5, summary.averageScore().orElseThrow());
        assertEquals(2, summary.ratingCount());
    }

    @Test
    void authorCannotRateOwnArticle() {
        Article saved = createArticle(developer);

        ValidationException exception = assertThrows(
                ValidationException.class, () -> ratingService.rate(saved.id(), developer, 4));

        assertEquals("You cannot rate your own article", exception.getMessage());
        assertEquals(0, wired.ratings.summaryFor(saved.id()).ratingCount());
    }

    @Test
    void scoreZeroIsRefusedWithExactMessage() {
        Article saved = createArticle(developer);

        ValidationException exception =
                assertThrows(ValidationException.class, () -> ratingService.rate(saved.id(), bob, 0));

        assertEquals("Score must be a whole number from 1 to 5", exception.getMessage());
        assertEquals(0, wired.ratings.summaryFor(saved.id()).ratingCount());
    }

    @Test
    void scoreSixIsRefusedWithExactMessage() {
        Article saved = createArticle(developer);

        ValidationException exception =
                assertThrows(ValidationException.class, () -> ratingService.rate(saved.id(), bob, 6));

        assertEquals("Score must be a whole number from 1 to 5", exception.getMessage());
        assertEquals(0, wired.ratings.summaryFor(saved.id()).ratingCount());
    }

    @Test
    void unknownArticleThrowsNotFound() {
        NotFoundException exception = assertThrows(
                NotFoundException.class, () -> ratingService.rate(MISSING_ARTICLE_ID, bob, 4));

        assertEquals("Article 999 was not found.", exception.getMessage());
    }

    @Test
    void adminCannotRateBeforeAnyRepositoryCall() {
        RejectingArticleRepository articles = new RejectingArticleRepository();
        RejectingRatingRepository ratings = new RejectingRatingRepository();
        RatingService rejectingService = new RatingService(new AccessPolicy(), articles, ratings, Clock.systemUTC());

        AuthorizationException exception =
                assertThrows(AuthorizationException.class, () -> rejectingService.rate(1, admin, 4));

        assertEquals("Developer or reviewer permission is required.", exception.getMessage());
        assertEquals(0, articles.callCount());
        assertEquals(0, ratings.callCount());
    }

    @Test
    void nullActorCannotRateBeforeAnyRepositoryCall() {
        RejectingArticleRepository articles = new RejectingArticleRepository();
        RejectingRatingRepository ratings = new RejectingRatingRepository();
        RatingService rejectingService = new RatingService(new AccessPolicy(), articles, ratings, Clock.systemUTC());

        ValidationException exception =
                assertThrows(ValidationException.class, () -> rejectingService.rate(1, null, 4));

        assertEquals("User is required.", exception.getMessage());
        assertEquals(0, articles.callCount());
        assertEquals(0, ratings.callCount());
    }

    private Article createArticle(User author) {
        ArticleDraft draft = ArticleCreationFixtures.completeDraft(wired.sql.id());
        return wired.service.createArticle(author, draft);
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

    private static final class RejectingRatingRepository implements RatingRepository {

        private int calls;

        int callCount() {
            return calls;
        }

        private void reject() {
            calls++;
            throw new AssertionError("Rating repository must not be called.");
        }

        @Override
        public Rating saveOrUpdate(Rating rating) {
            reject();
            return rating;
        }

        @Override
        public RatingSummary summaryFor(int articleId) {
            reject();
            return RatingSummary.none();
        }
    }
}
