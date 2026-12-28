package com.devconnect.cli;

import java.time.Clock;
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

class AllArticlesFlowTest {

    private WiredArticles wired;
    private User developer;
    private User bob;
    private User reviewer;
    private User admin;

    @BeforeEach
    void setUp() {
        wired = ArticleCreationFixtures.wiredArticles();
        developer = ArticleCreationFixtures.user(1, "alice", Role.DEVELOPER);
        bob = ArticleCreationFixtures.user(4, "bob", Role.DEVELOPER);
        reviewer = ArticleCreationFixtures.user(2, "rita", Role.REVIEWER);
        admin = ArticleCreationFixtures.user(3, "ada", Role.ADMIN);
    }

    @Test
    void nonEmptyArticleListPrintsHeadingHeaderAndRowsInMixedStatus() {
        Article first = createNamed(developer, "Alice unverified");
        Article second = createNamed(bob, "Bob unverified");
        Article third = createNamed(developer, "Alice verified");
        Article fourth = createNamed(bob, "Bob verified");
        Article fifth = createNamed(developer, "Alice edited");
        wired.articles.updateVerificationStatus(third.id(), VerificationStatus.VERIFIED);
        wired.articles.updateVerificationStatus(fourth.id(), VerificationStatus.VERIFIED);
        wired.service.editArticle(reviewer, fifth.id(), editedTitle("Alice edited v2"), "Clarified the lock order");
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        AllArticlesFlow flow = new AllArticlesFlow(console, wired.service);

        flow.run(admin);

        String printed = console.capturedOutput();
        String header = "ID | Title            | Technology | Status     | Author        | Version";
        String firstRow = "1  | Alice unverified | SQL        | UNVERIFIED | alice Example | v1";
        String secondRow = "2  | Bob unverified   | SQL        | UNVERIFIED | bob Example   | v1";
        String thirdRow = "3  | Alice verified   | SQL        | VERIFIED   | alice Example | v1";
        String fourthRow = "4  | Bob verified     | SQL        | VERIFIED   | bob Example   | v1";
        String fifthRow = "5  | Alice edited v2  | SQL        | UNVERIFIED | alice Example | v2";
        assertTrue(printed.contains(AllArticlesFlow.HEADING));
        assertTrue(printed.contains(header));
        assertTrue(printed.contains(firstRow));
        assertTrue(printed.contains(secondRow));
        assertTrue(printed.contains(thirdRow));
        assertTrue(printed.contains(fourthRow));
        assertTrue(printed.contains(fifthRow));
        assertTrue(printed.indexOf(firstRow) < printed.indexOf(secondRow));
        assertTrue(printed.indexOf(secondRow) < printed.indexOf(thirdRow));
        assertTrue(printed.indexOf(thirdRow) < printed.indexOf(fourthRow));
        assertTrue(printed.indexOf(fourthRow) < printed.indexOf(fifthRow));
        assertFalse(printed.contains("stored-hash-"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void emptyArticleListPrintsEmptyMessageWithoutTableHeader() {
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        AllArticlesFlow flow = new AllArticlesFlow(console, wired.service);

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(AllArticlesFlow.EMPTY_MESSAGE));
        assertFalse(printed.contains(AllArticlesFlow.HEADING));
        assertFalse(printed.contains("ID | Title            | Technology | Status     | Author        | Version"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void developerPrintsAdminPermissionMessageWithoutTableOrStackTrace() {
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        AllArticlesFlow flow = new AllArticlesFlow(console, wired.service);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Admin permission is required."));
        assertFalse(printed.contains(AllArticlesFlow.HEADING));
        assertFalse(printed.contains("ID | Title            | Technology | Status     | Author        | Version"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void reviewerPrintsAdminPermissionMessageWithoutTableOrStackTrace() {
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        AllArticlesFlow flow = new AllArticlesFlow(console, wired.service);

        flow.run(reviewer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Admin permission is required."));
        assertFalse(printed.contains(AllArticlesFlow.HEADING));
        assertFalse(printed.contains("ID | Title            | Technology | Status     | Author        | Version"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void dataAccessFailurePrintsMessageWithoutStackTrace() {
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        AllArticlesFlow flow = new AllArticlesFlow(console, failingArticleService());

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Articles could not be loaded."));
        assertFalse(printed.contains(AllArticlesFlow.HEADING));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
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
