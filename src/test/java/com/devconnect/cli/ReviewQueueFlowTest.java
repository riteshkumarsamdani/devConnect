package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.CodeSnippet;
import com.devconnect.domain.Role;
import com.devconnect.domain.Solution;
import com.devconnect.domain.Tag;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.AdminArticleItem;
import com.devconnect.dto.ArticleDraft;
import com.devconnect.dto.AuthoredArticleItem;
import com.devconnect.dto.ReviewQueueItem;
import com.devconnect.exception.DataAccessException;
import com.devconnect.repository.ArticleRepository;
import com.devconnect.repository.memory.ImmediateTransactionManager;
import com.devconnect.repository.memory.InMemoryVerificationRepository;
import com.devconnect.service.AccessPolicy;
import com.devconnect.service.ArticleCreationFixtures;
import com.devconnect.service.ArticleCreationFixtures.WiredArticles;
import com.devconnect.service.VerificationService;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReviewQueueFlowTest {

    private static final LocalDateTime EARLIER = LocalDateTime.of(2026, 12, 21, 10, 0);
    private static final LocalDateTime LATER = LocalDateTime.of(2026, 12, 22, 11, 30);

    private WiredArticles wired;
    private User developer;
    private User reviewer;
    private User admin;

    @BeforeEach
    void setUp() {
        wired = ArticleCreationFixtures.wiredArticles();
        developer = ArticleCreationFixtures.user(1, "alice", Role.DEVELOPER);
        reviewer = ArticleCreationFixtures.user(2, "rita", Role.REVIEWER);
        admin = ArticleCreationFixtures.user(3, "ada", Role.ADMIN);
    }

    @Test
    void nonEmptyQueuePrintsHeadingHeaderAndUnverifiedRowsOnly() {
        Article later = createNamed(developer, "Later deadlock");
        Article earlier = createNamed(developer, "Earlier deadlock");
        Article verified = createNamed(reviewer, "Reviewer verified article");
        stamp(later, LATER, VerificationStatus.UNVERIFIED);
        stamp(earlier, EARLIER, VerificationStatus.UNVERIFIED);
        stamp(verified, EARLIER, VerificationStatus.VERIFIED);
        ScriptedConsoleIO console = new ScriptedConsoleIO("");
        ReviewQueueFlow flow = reviewQueueFlow(console, wired.articles);

        flow.run(reviewer);

        String printed = console.capturedOutput();
        String header = "ID | Title            | Technology | Author        | Version | Updated";
        String earlierRow = "2  | Earlier deadlock | SQL        | alice Example | v1      | 2026-12-21 10:00";
        String laterRow = "1  | Later deadlock   | SQL        | alice Example | v1      | 2026-12-22 11:30";
        assertTrue(printed.contains(ReviewQueueFlow.HEADING));
        assertTrue(printed.contains(header));
        assertTrue(printed.contains(earlierRow));
        assertTrue(printed.contains(laterRow));
        assertTrue(printed.indexOf(earlierRow) < printed.indexOf(laterRow));
        assertEquals(EARLIER, reload(earlier).updatedAt());
        assertEquals(LATER, reload(later).updatedAt());
        assertFalse(printed.contains(verified.title()));
        assertFalse(printed.contains("stored-hash-"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void reviewerOwnUnverifiedArticleIsOmittedFromTheQueue() {
        Article own = createNamed(reviewer, "Reviewer own unverified");
        Article other = createNamed(developer, "Developer unverified");
        ScriptedConsoleIO console = new ScriptedConsoleIO("");
        ReviewQueueFlow flow = reviewQueueFlow(console, wired.articles);

        flow.run(reviewer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(other.title()));
        assertFalse(printed.contains(own.title()));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void emptyQueuePrintsTheEmptyMessageWithoutATableHeader() {
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        ReviewQueueFlow flow = reviewQueueFlow(console, wired.articles);

        flow.run(reviewer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(ReviewQueueFlow.EMPTY_MESSAGE));
        assertFalse(printed.contains(ReviewQueueFlow.HEADING));
        assertFalse(printed.contains("ID | Title            | Technology | Author        | Version | Updated"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void developerQueueRequestPrintsTheReviewerPermissionMessage() {
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        ReviewQueueFlow flow = reviewQueueFlow(console, wired.articles);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Reviewer permission is required."));
        assertFalse(printed.contains(ReviewQueueFlow.HEADING));
        assertFalse(printed.contains("ID | Title            | Technology | Author        | Version | Updated"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void adminQueueRequestPrintsTheReviewerPermissionMessage() {
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        ReviewQueueFlow flow = reviewQueueFlow(console, wired.articles);

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Reviewer permission is required."));
        assertFalse(printed.contains(ReviewQueueFlow.HEADING));
        assertFalse(printed.contains("ID | Title            | Technology | Author        | Version | Updated"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void dataAccessFailurePrintsTheMessageWithoutAStackTrace() {
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        ReviewQueueFlow flow = reviewQueueFlow(console, new FailingArticleRepository());

        flow.run(reviewer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Articles could not be loaded."));
        assertFalse(printed.contains(ReviewQueueFlow.HEADING));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void blankVerifyIdReturnsWithoutVerifying() {
        createNamed(developer, "Later deadlock");
        ScriptedConsoleIO console = new ScriptedConsoleIO("");
        ReviewQueueFlow flow = reviewQueueFlow(console, wired.articles);

        flow.run(reviewer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(ListedIdPrompt.VERIFY_ARTICLE_PROMPT));
        assertFalse(printed.contains(VerifyArticleFlow.STATUS_PROMPT));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void listedQueueIdDelegatesDirectlyToVerification() {
        Article saved = createNamed(developer, "Queued deadlock");
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                String.valueOf(saved.id()), "1", "Checked on 3.2", "n");
        ReviewQueueFlow flow = reviewQueueFlow(console, wired.articles);

        flow.run(reviewer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Article " + saved.id() + " marked VERIFIED."));
        assertEquals(VerificationStatus.VERIFIED, reload(saved).status());
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void nonNumericAndUnlistedQueueIdsRepromptBeforeVerifying() {
        createNamed(developer, "Queued deadlock");
        ScriptedConsoleIO console = new ScriptedConsoleIO("abc", "99", "");
        ReviewQueueFlow flow = reviewQueueFlow(console, wired.articles);

        flow.run(reviewer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Please enter a number."));
        assertTrue(printed.contains(ListedIdPrompt.INVALID_LISTED_ARTICLE));
        assertFalse(printed.contains(VerifyArticleFlow.STATUS_PROMPT));
        assertFalse(printed.contains("at com.devconnect"));
    }

    private ReviewQueueFlow reviewQueueFlow(ScriptedConsoleIO console, ArticleRepository articles) {
        VerificationService verificationService = new VerificationService(
                new AccessPolicy(),
                articles,
                wired.verifications,
                wired.transactions, Clock.systemUTC());
        VerifyArticleFlow verifyArticleFlow =
                new VerifyArticleFlow(console, wired.service, verificationService, new ArticleView());
        return new ReviewQueueFlow(console, verificationService, verifyArticleFlow);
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

    private static final class FailingArticleRepository implements ArticleRepository {

        @Override
        public int insert(Article article) {
            throw new DataAccessException("Articles could not be loaded.");
        }

        @Override
        public Optional<Article> findById(int articleId) {
            throw new DataAccessException("Articles could not be loaded.");
        }

        @Override
        public void updateContent(Article article) {
            throw new DataAccessException("Articles could not be loaded.");
        }

        @Override
        public Solution addSolution(int articleId, Solution solution) {
            throw new DataAccessException("Articles could not be loaded.");
        }

        @Override
        public CodeSnippet addSnippet(int solutionId, CodeSnippet snippet) {
            throw new DataAccessException("Articles could not be loaded.");
        }

        @Override
        public void updateSolution(Solution solution) {
            throw new DataAccessException("Articles could not be loaded.");
        }

        @Override
        public void addTag(int articleId, Tag tag) {
            throw new DataAccessException("Articles could not be loaded.");
        }

        @Override
        public List<AuthoredArticleItem> findByAuthor(int authorId) {
            throw new DataAccessException("Articles could not be loaded.");
        }

        @Override
        public List<AdminArticleItem> findAll() {
            throw new DataAccessException("Articles could not be loaded.");
        }

        @Override
        public List<ReviewQueueItem> findUnverified(int reviewerId) {
            throw new DataAccessException("Articles could not be loaded.");
        }

        @Override
        public void updateVerificationStatus(int articleId, VerificationStatus status) {
            throw new DataAccessException("Articles could not be loaded.");
        }
    }
}
