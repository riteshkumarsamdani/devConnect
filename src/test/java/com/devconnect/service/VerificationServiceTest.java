package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.CodeSnippet;
import com.devconnect.domain.Role;
import com.devconnect.domain.Solution;
import com.devconnect.domain.Tag;
import com.devconnect.domain.User;
import com.devconnect.domain.Verification;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.AdminArticleItem;
import com.devconnect.dto.ArticleDraft;
import com.devconnect.dto.AuthoredArticleItem;
import com.devconnect.dto.ReviewQueueItem;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.ArticleRepository;
import com.devconnect.service.ArticleCreationFixtures.WiredArticles;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class VerificationServiceTest {

    private static final LocalDateTime EARLIER = LocalDateTime.of(2026, 12, 21, 10, 0);
    private static final LocalDateTime LATER = LocalDateTime.of(2026, 12, 22, 11, 30);
    private static final String VERIFY_NOTE = "Checked on 3.2";
    private static final String RETURN_NOTE = "Needs update";
    private static final int MISSING_ARTICLE_ID = 999;

    private WiredArticles wired;
    private VerificationService verificationService;
    private User developer;
    private User reviewer;
    private User admin;

    @BeforeEach
    void setUp() {
        wired = ArticleCreationFixtures.wiredArticles();
        verificationService = verificationService(wired.articles);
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
        VerificationService service = verificationService(articles);

        AuthorizationException exception = assertThrows(
                AuthorizationException.class, () -> service.getUnverifiedQueue(developer));

        assertEquals(AccessPolicy.REVIEWER_PERMISSION_REQUIRED, exception.getMessage());
        assertEquals(0, articles.findUnverifiedCalls());
    }

    @Test
    void adminCannotLoadTheReviewQueue() {
        RejectingArticleRepository articles = new RejectingArticleRepository();
        VerificationService service = verificationService(articles);

        AuthorizationException exception =
                assertThrows(AuthorizationException.class, () -> service.getUnverifiedQueue(admin));

        assertEquals(AccessPolicy.REVIEWER_PERMISSION_REQUIRED, exception.getMessage());
        assertEquals(0, articles.findUnverifiedCalls());
    }

    @Test
    void nullActorCannotLoadTheReviewQueue() {
        RejectingArticleRepository articles = new RejectingArticleRepository();
        VerificationService service = verificationService(articles);

        ValidationException exception =
                assertThrows(ValidationException.class, () -> service.getUnverifiedQueue(null));

        assertEquals(AccessPolicy.USER_REQUIRED, exception.getMessage());
        assertEquals(0, articles.findUnverifiedCalls());
    }

    @Test
    void reviewerVerifiesAnotherUsersArticle() {
        Article saved = createNamed(developer, "Nightly batch deadlock");
        Article before = reload(saved);
        LocalDateTime startedAt = LocalDateTime.now(Clock.systemUTC()).minusSeconds(1);

        Verification recorded = verificationService.setStatus(
                reviewer, saved.id(), VerificationStatus.VERIFIED, VERIFY_NOTE);
        Article after = reload(saved);
        Verification latest = wired.verifications.findLatest(saved.id()).orElseThrow();

        assertEquals(VerificationStatus.VERIFIED, recorded.status());
        assertEquals(reviewer, recorded.reviewer());
        assertEquals(VERIFY_NOTE, recorded.note());
        assertFalse(recorded.reviewedAt().isBefore(startedAt));
        assertEquals(recorded, latest);
        assertEquals(VerificationStatus.VERIFIED, after.status());
        assertEquals(before.currentVersion(), after.currentVersion());
        assertEquals(before.updatedAt(), after.updatedAt());
        assertEquals(before.title(), after.title());
        assertEquals(before.problemDescription(), after.problemDescription());
        assertEquals(before.author(), after.author());
        assertTrue(wired.articleVersions.findByArticle(saved.id()).isEmpty());
        assertEquals(Set.of(), after.contributors());
    }

    @Test
    void reviewerReturnsVerifiedArticleToUnverifiedWithNote() {
        Article saved = createNamed(developer, "Nightly batch deadlock");
        verificationService.setStatus(reviewer, saved.id(), VerificationStatus.VERIFIED, VERIFY_NOTE);

        Verification recorded = verificationService.setStatus(
                reviewer, saved.id(), VerificationStatus.UNVERIFIED, RETURN_NOTE);
        Article after = reload(saved);
        Verification latest = wired.verifications.findLatest(saved.id()).orElseThrow();

        assertEquals(VerificationStatus.UNVERIFIED, recorded.status());
        assertEquals(RETURN_NOTE, recorded.note());
        assertEquals(recorded, latest);
        assertEquals(RETURN_NOTE, latest.note());
        assertEquals(VerificationStatus.UNVERIFIED, after.status());
    }

    @Test
    void reviewerReverifiesAlreadyVerifiedArticle() {
        Article saved = createNamed(developer, "Nightly batch deadlock");
        Verification first = verificationService.setStatus(
                reviewer, saved.id(), VerificationStatus.VERIFIED, VERIFY_NOTE);

        Verification second = verificationService.setStatus(
                reviewer, saved.id(), VerificationStatus.VERIFIED, "Checked again on 3.3");
        Verification latest = wired.verifications.findLatest(saved.id()).orElseThrow();

        assertTrue(second.id() > first.id());
        assertEquals(VerificationStatus.VERIFIED, second.status());
        assertEquals("Checked again on 3.3", second.note());
        assertEquals(second, latest);
        assertEquals(VerificationStatus.VERIFIED, reload(saved).status());
    }

    @Test
    void authorReviewerCannotVerifyOwnArticle() {
        Article saved = createNamed(reviewer, "Reviewer owned deadlock");

        AuthorizationException exception = assertThrows(
                AuthorizationException.class,
                () -> verificationService.setStatus(
                        reviewer, saved.id(), VerificationStatus.VERIFIED, VERIFY_NOTE));

        assertEquals(VerificationService.SELF_VERIFICATION_REFUSED, exception.getMessage());
        assertTrue(wired.verifications.findLatest(saved.id()).isEmpty());
        assertEquals(VerificationStatus.UNVERIFIED, reload(saved).status());
    }

    @Test
    void blankNoteIsRejected() {
        Article saved = createNamed(developer, "Nightly batch deadlock");

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> verificationService.setStatus(
                        reviewer, saved.id(), VerificationStatus.VERIFIED, "  "));

        assertEquals(VerificationService.NOTE_REQUIRED, exception.getMessage());
        assertTrue(wired.verifications.findLatest(saved.id()).isEmpty());
        assertEquals(VerificationStatus.UNVERIFIED, reload(saved).status());
    }

    @Test
    void nullStatusIsRejected() {
        Article saved = createNamed(developer, "Nightly batch deadlock");

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> verificationService.setStatus(reviewer, saved.id(), null, VERIFY_NOTE));

        assertEquals(VerificationService.STATUS_REQUIRED, exception.getMessage());
        assertTrue(wired.verifications.findLatest(saved.id()).isEmpty());
        assertEquals(VerificationStatus.UNVERIFIED, reload(saved).status());
    }

    @Test
    void missingArticleIdIsRejected() {
        NotFoundException exception = assertThrows(
                NotFoundException.class,
                () -> verificationService.setStatus(
                        reviewer, MISSING_ARTICLE_ID, VerificationStatus.VERIFIED, VERIFY_NOTE));

        assertEquals("Article 999 was not found.", exception.getMessage());
        assertTrue(wired.verifications.findLatest(MISSING_ARTICLE_ID).isEmpty());
    }

    @Test
    void developerCannotSetStatus() {
        RejectingArticleRepository articles = new RejectingArticleRepository();
        VerificationService service = verificationService(articles);

        AuthorizationException exception = assertThrows(
                AuthorizationException.class,
                () -> service.setStatus(developer, 1, VerificationStatus.VERIFIED, VERIFY_NOTE));

        assertEquals(AccessPolicy.REVIEWER_PERMISSION_REQUIRED, exception.getMessage());
        assertEquals(0, articles.findByIdCalls());
        assertEquals(0, articles.updateVerificationStatusCalls());
    }

    @Test
    void adminCannotSetStatus() {
        RejectingArticleRepository articles = new RejectingArticleRepository();
        VerificationService service = verificationService(articles);

        AuthorizationException exception = assertThrows(
                AuthorizationException.class,
                () -> service.setStatus(admin, 1, VerificationStatus.VERIFIED, VERIFY_NOTE));

        assertEquals(AccessPolicy.REVIEWER_PERMISSION_REQUIRED, exception.getMessage());
        assertEquals(0, articles.findByIdCalls());
        assertEquals(0, articles.updateVerificationStatusCalls());
    }

    @Test
    void nullActorCannotSetStatus() {
        RejectingArticleRepository articles = new RejectingArticleRepository();
        VerificationService service = verificationService(articles);

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> service.setStatus(null, 1, VerificationStatus.VERIFIED, VERIFY_NOTE));

        assertEquals(AccessPolicy.USER_REQUIRED, exception.getMessage());
        assertEquals(0, articles.findByIdCalls());
        assertEquals(0, articles.updateVerificationStatusCalls());
    }

    private VerificationService verificationService(ArticleRepository articles) {
        return new VerificationService(
                new AccessPolicy(), articles, wired.verifications, wired.transactions, Clock.systemUTC());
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
        private int findByIdCalls;
        private int findAllCalls;
        private int updateVerificationStatusCalls;

        int findUnverifiedCalls() {
            return findUnverifiedCalls;
        }

        int findByIdCalls() {
            return findByIdCalls;
        }

        int findAllCalls() {
            return findAllCalls;
        }

        int updateVerificationStatusCalls() {
            return updateVerificationStatusCalls;
        }

        @Override
        public int insert(Article article) {
            throw new AssertionError("Article repository must not be called.");
        }

        @Override
        public Optional<Article> findById(int articleId) {
            findByIdCalls++;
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
        public void addTag(int articleId, Tag tag) {
            throw new AssertionError("Article repository must not be called.");
        }

        @Override
        public List<AuthoredArticleItem> findByAuthor(int authorId) {
            throw new AssertionError("Article repository must not be called.");
        }

        @Override
        public List<AdminArticleItem> findAll() {
            findAllCalls++;
            throw new AssertionError("Article repository must not be called.");
        }

        @Override
        public List<ReviewQueueItem> findUnverified(int reviewerId) {
            findUnverifiedCalls++;
            throw new AssertionError("findUnverified must not be called before authorization.");
        }

        @Override
        public void updateVerificationStatus(int articleId, VerificationStatus status) {
            updateVerificationStatusCalls++;
            throw new AssertionError("Article repository must not be called before authorization.");
        }
    }
}
