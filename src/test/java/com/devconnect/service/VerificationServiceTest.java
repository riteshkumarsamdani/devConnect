package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.CodeSnippet;
import com.devconnect.domain.Role;
import com.devconnect.domain.Solution;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ArticleDraft;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.dto.ReviewQueueItem;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.ArticleRepository;
import com.devconnect.service.ArticleCreationFixtures.WiredArticles;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class VerificationServiceTest {

    private static final LocalDateTime EARLIER = LocalDateTime.of(2026, 12, 21, 10, 0);
    private static final LocalDateTime LATER = LocalDateTime.of(2026, 12, 22, 11, 30);

    private WiredArticles wired;
    private VerificationService verificationService;
    private User developer;
    private User reviewer;
    private User admin;

    @BeforeEach
    void setUp() {
        wired = ArticleCreationFixtures.wiredArticles();
        verificationService = new VerificationService(new AccessPolicy(), wired.articles);
        developer = ArticleCreationFixtures.user(1, "alice", Role.DEVELOPER);
        reviewer = ArticleCreationFixtures.user(2, "rita", Role.REVIEWER);
        admin = ArticleCreationFixtures.user(3, "ada", Role.ADMIN);
    }

    @Test
    void reviewerQueueListsUnverifiedDeveloperArticlesOldestFirst() {
        Article later = createNamed(developer, "Later deadlock");
        Article earlier = createNamed(developer, "Earlier deadlock");
        Article verified = createNamed(reviewer, "Reviewer verified article");
        stamp(later, LATER, VerificationStatus.UNVERIFIED);
        stamp(earlier, EARLIER, VerificationStatus.UNVERIFIED);
        stamp(verified, EARLIER, VerificationStatus.VERIFIED);

        List<ReviewQueueItem> queue = verificationService.getUnverifiedQueue(reviewer);

        assertEquals(2, queue.size());
        assertEquals(queueItem(reload(earlier)), queue.getFirst());
        assertEquals(queueItem(reload(later)), queue.get(1));
        assertTrue(queue.stream().noneMatch(item -> item.id() == verified.id()));
    }

    @Test
    void reviewerQueueIsEmptyWhenNoArticlesExist() {
        List<ReviewQueueItem> queue = verificationService.getUnverifiedQueue(reviewer);

        assertTrue(queue.isEmpty());
    }

    @Test
    void reviewerQueueIsEmptyWhenEveryArticleIsVerified() {
        Article first = createNamed(developer, "First deadlock");
        Article second = createNamed(developer, "Second deadlock");
        stamp(first, EARLIER, VerificationStatus.VERIFIED);
        stamp(second, LATER, VerificationStatus.VERIFIED);

        List<ReviewQueueItem> queue = verificationService.getUnverifiedQueue(reviewer);

        assertTrue(queue.isEmpty());
    }

    @Test
    void developerCannotLoadTheReviewQueue() {
        RejectingArticleRepository articles = new RejectingArticleRepository();
        VerificationService service = new VerificationService(new AccessPolicy(), articles);

        AuthorizationException exception = assertThrows(
                AuthorizationException.class, () -> service.getUnverifiedQueue(developer));

        assertEquals(AccessPolicy.REVIEWER_PERMISSION_REQUIRED, exception.getMessage());
        assertEquals(0, articles.findUnverifiedCalls());
    }

    @Test
    void adminCannotLoadTheReviewQueue() {
        RejectingArticleRepository articles = new RejectingArticleRepository();
        VerificationService service = new VerificationService(new AccessPolicy(), articles);

        AuthorizationException exception =
                assertThrows(AuthorizationException.class, () -> service.getUnverifiedQueue(admin));

        assertEquals(AccessPolicy.REVIEWER_PERMISSION_REQUIRED, exception.getMessage());
        assertEquals(0, articles.findUnverifiedCalls());
    }

    @Test
    void nullActorCannotLoadTheReviewQueue() {
        RejectingArticleRepository articles = new RejectingArticleRepository();
        VerificationService service = new VerificationService(new AccessPolicy(), articles);

        ValidationException exception =
                assertThrows(ValidationException.class, () -> service.getUnverifiedQueue(null));

        assertEquals(AccessPolicy.USER_REQUIRED, exception.getMessage());
        assertEquals(0, articles.findUnverifiedCalls());
    }

    private Article createNamed(User author, String title) {
        ArticleDraft draft = ArticleCreationFixtures.completeDraft(wired.sql.id());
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

    private void stamp(Article article, LocalDateTime updatedAt, VerificationStatus status) {
        Article stored = reload(article);
        wired.articles.updateContent(new Article(
                stored.id(),
                stored.title(),
                stored.category(),
                stored.problemDescription(),
                stored.environment(),
                stored.rootCause(),
                stored.troubleshootingSteps(),
                status,
                stored.author(),
                stored.currentVersion(),
                stored.createdAt(),
                updatedAt,
                stored.solutions(),
                stored.tags(),
                stored.contributors()));
    }

    private Article reload(Article article) {
        return wired.articles.findById(article.id()).orElseThrow();
    }

    private static ReviewQueueItem queueItem(Article article) {
        return new ReviewQueueItem(
                article.id(),
                article.title(),
                article.category().name(),
                article.author().fullName(),
                article.currentVersion(),
                article.updatedAt());
    }

    private static final class RejectingArticleRepository implements ArticleRepository {

        private int findUnverifiedCalls;

        int findUnverifiedCalls() {
            return findUnverifiedCalls;
        }

        @Override
        public int insert(Article article) {
            throw new AssertionError("Article repository must not be called.");
        }

        @Override
        public Optional<Article> findById(int articleId) {
            throw new AssertionError("Article repository must not be called.");
        }

        @Override
        public void updateContent(Article article) {
            throw new AssertionError("Article repository must not be called.");
        }

        @Override
        public Solution addSolution(int articleId, Solution solution) {
            throw new AssertionError("Article repository must not be called.");
        }

        @Override
        public CodeSnippet addSnippet(int solutionId, CodeSnippet snippet) {
            throw new AssertionError("Article repository must not be called.");
        }

        @Override
        public void updateSolution(Solution solution) {
            throw new AssertionError("Article repository must not be called.");
        }

        @Override
        public List<ArticleSummary> findByAuthor(int authorId) {
            throw new AssertionError("Article repository must not be called.");
        }

        @Override
        public List<ArticleSummary> findAll() {
            throw new AssertionError("Article repository must not be called.");
        }

        @Override
        public List<ReviewQueueItem> findUnverified() {
            findUnverifiedCalls++;
            throw new AssertionError("findUnverified must not be called before authorization.");
        }
    }
}
