package com.devconnect.cli;

import java.time.Clock;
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
import com.devconnect.dto.ArticleEdit;
import com.devconnect.dto.AuthoredArticleItem;
import com.devconnect.dto.ReviewQueueItem;
import com.devconnect.exception.DataAccessException;
import com.devconnect.repository.ArticleRepository;
import com.devconnect.repository.memory.ImmediateTransactionManager;
import com.devconnect.service.AccessPolicy;
import com.devconnect.service.ArticleCreationFixtures;
import com.devconnect.service.ArticleCreationFixtures.WiredArticles;
import com.devconnect.service.ArticleRevisionWriter;
import com.devconnect.service.ArticleService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MyArticlesFlowTest {

    private WiredArticles wired;
    private User developer;
    private User bob;
    private User admin;

    @BeforeEach
    void setUp() {
        wired = ArticleCreationFixtures.wiredArticles();
        developer = ArticleCreationFixtures.user(1, "alice", Role.DEVELOPER);
        bob = ArticleCreationFixtures.user(4, "bob", Role.DEVELOPER);
        admin = ArticleCreationFixtures.user(3, "ada", Role.ADMIN);
    }

    @Test
    void nonEmptyListPrintsHeadingHeaderAndRowsInIdOrder() {
        Article first = createNamed(developer, "Alice verified");
        createNamed(bob, "Bob article");
        Article second = createNamed(developer, "Alice edited");
        wired.articles.updateVerificationStatus(first.id(), VerificationStatus.VERIFIED);
        wired.service.editArticle(developer, second.id(), editedTitle("Alice edited v2"), "Clarified the lock order");
        ScriptedConsoleIO console = new ScriptedConsoleIO("");
        MyArticlesFlow flow = myArticlesFlow(console, wired.service);

        flow.run(developer);

        String printed = console.capturedOutput();
        String header = "ID | Title           | Technology | Status     | Version";
        String verifiedRow = "1  | Alice verified  | SQL        | VERIFIED   | v1";
        String editedRow = "3  | Alice edited v2 | SQL        | UNVERIFIED | v2";
        assertTrue(printed.contains(MyArticlesFlow.HEADING));
        assertTrue(printed.contains(header));
        assertTrue(printed.contains(verifiedRow));
        assertTrue(printed.contains(editedRow));
        assertTrue(printed.indexOf(verifiedRow) < printed.indexOf(editedRow));
        assertEquals(VerificationStatus.VERIFIED, reload(first).status());
        assertEquals("Alice edited v2", reload(second).title());
        assertFalse(printed.contains("Bob article"));
        assertFalse(printed.contains("stored-hash-"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void emptyListPrintsExactEmptyMessageWithoutTableHeader() {
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        MyArticlesFlow flow = myArticlesFlow(console, wired.service);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(MyArticlesFlow.EMPTY_MESSAGE));
        assertFalse(printed.contains(ListedIdPrompt.OPEN_ARTICLE_PROMPT));
        assertFalse(printed.contains(MyArticlesFlow.HEADING));
        assertFalse(printed.contains("ID | Title           | Technology | Status     | Version"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void contributorOnlyArticlesAreOmitted() {
        Article bobArticle = createNamed(bob, "Bob contributor article");
        wired.service.editArticle(
                developer, bobArticle.id(), editedTitle("Bob contributor article v2"), "Clarified the lock order");
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        MyArticlesFlow flow = myArticlesFlow(console, wired.service);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(MyArticlesFlow.EMPTY_MESSAGE));
        assertFalse(printed.contains("Bob contributor article"));
        assertFalse(printed.contains(MyArticlesFlow.HEADING));
        assertFalse(printed.contains("ID | Title           | Technology | Status     | Version"));
    }

    @Test
    void adminPrintsAuthorPermissionMessageWithoutTableOrStackTrace() {
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        MyArticlesFlow flow = myArticlesFlow(console, wired.service);

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Developer or reviewer permission is required."));
        assertFalse(printed.contains(MyArticlesFlow.HEADING));
        assertFalse(printed.contains("ID | Title           | Technology | Status     | Version"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void dataAccessFailurePrintsMessageWithoutStackTrace() {
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        MyArticlesFlow flow = myArticlesFlow(console, failingArticleService());

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Articles could not be loaded."));
        assertFalse(printed.contains(MyArticlesFlow.HEADING));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void blankArticleIdReturnsWithoutOpening() {
        createNamed(developer, "Alice verified");
        ScriptedConsoleIO console = new ScriptedConsoleIO("");
        MyArticlesFlow flow = myArticlesFlow(console, wired.service);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(ListedIdPrompt.OPEN_ARTICLE_PROMPT));
        assertFalse(printed.contains("Article actions"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void listedArticleIdOpensTheArticleDirectly() {
        Article saved = createNamed(developer, "Alice verified");
        ScriptedConsoleIO console = new ScriptedConsoleIO(String.valueOf(saved.id()), "5");
        MyArticlesFlow flow = myArticlesFlow(console, wired.service);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Article #" + saved.id() + ": " + saved.title()));
        assertTrue(printed.contains("Article actions"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void nonNumericAndUnlistedIdsRepromptBeforeOpening() {
        createNamed(developer, "Alice verified");
        ScriptedConsoleIO console = new ScriptedConsoleIO("abc", "99", "");
        MyArticlesFlow flow = myArticlesFlow(console, wired.service);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Please enter a number."));
        assertTrue(printed.contains(ListedIdPrompt.INVALID_LISTED_ARTICLE));
        assertFalse(printed.contains("Article actions"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    private MyArticlesFlow myArticlesFlow(ScriptedConsoleIO console, ArticleService articleService) {
        OpenArticleFlow openArticleFlow = new OpenArticleFlow(
                console,
                wired.service,
                new ArticleView(),
                new EditArticleFlow(console, wired.service),
                new VersionHistoryFlow(console, wired.service),
                wired.ratingService,
                wired.encounterService);
        return new MyArticlesFlow(console, articleService, openArticleFlow);
    }

    private ArticleService failingArticleService() {
        ArticleRepository articles = new FailingArticleRepository();
        ImmediateTransactionManager transactions = new ImmediateTransactionManager();
        return new ArticleService(
                new AccessPolicy(),
                wired.validator,
                articles,
                wired.tags,
                wired.categories,
                wired.articleVersions,
                wired.verifications,
                wired.ratings,
                wired.encounters,
                transactions,
                new ArticleRevisionWriter(articles, wired.articleVersions, wired.contributors, transactions, Clock.systemUTC()), Clock.systemUTC());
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

    private Article reload(Article article) {
        return wired.articles.findById(article.id()).orElseThrow();
    }

    private static ArticleEdit editedTitle(String title) {
        return new ArticleEdit(
                title,
                "Two updates wait on each other.",
                "PostgreSQL 16",
                "Lock order differs between jobs.",
                "Lock the parent row first.");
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
