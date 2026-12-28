package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.dto.SearchCriteria;
import com.devconnect.repository.SearchRepository;
import com.devconnect.repository.memory.InMemoryCategoryRepository;
import com.devconnect.repository.memory.InMemoryUserRepository;
import com.devconnect.service.AccessPolicy;
import com.devconnect.service.ArticleCreationFixtures;
import com.devconnect.service.ArticleCreationFixtures.WiredArticles;
import com.devconnect.service.AuthService;
import com.devconnect.service.CategoryService;
import com.devconnect.service.PasswordHasher;
import com.devconnect.service.ReportService;
import com.devconnect.service.SearchService;
import com.devconnect.service.SessionContext;
import com.devconnect.service.VerificationService;
import com.devconnect.repository.memory.InMemoryReportRepository;
import com.devconnect.repository.memory.InMemoryStore;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ReviewerMenuTest {

    private static final String SEARCH_ARTICLES_OPTION = "1";
    private static final String CREATE_ARTICLE_OPTION = "2";
    private static final String OPEN_ARTICLE_OPTION = "3";
    private static final String REVIEW_QUEUE_OPTION = "6";
    private static final String VERIFY_ARTICLE_OPTION = "7";
    private static final String CATEGORIES_OPTION = "8";
    private static final String SUMMARY_OPTION = "9";
    private static final String CHANGE_PASSWORD_OPTION = "10";
    private static final String SIGN_OUT_OPTION = "11";
    private static final String BACK_OPTION = "5";
    private static final String CATEGORIES_BACK_OPTION = "3";
    private static final String ADD_CATEGORY_OPTION = "2";

    @Test
    void reviewerMenuDisplaysTheCreateArticleOption() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(SIGN_OUT_OPTION);
        SessionContext session = signedInSession(reviewer());
        ReviewerMenu menu = reviewerMenu(console, session, wiredArticles());

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(ReviewerMenu.TITLE));
        assertTrue(printed.contains("1. " + DeveloperMenu.SEARCH_ARTICLES_LABEL));
        assertTrue(printed.contains("2. " + DeveloperMenu.CREATE_ARTICLE_LABEL));
        assertTrue(printed.contains("3. " + DeveloperMenu.OPEN_ARTICLE_LABEL));
        assertTrue(printed.contains("4. " + DeveloperMenu.MY_ARTICLES_LABEL));
        assertTrue(printed.contains("5. " + DeveloperMenu.FREQUENT_PROBLEMS_LABEL));
        assertTrue(printed.contains("6. " + ReviewerMenu.REVIEW_QUEUE_LABEL));
        assertTrue(printed.contains("7. " + ReviewerMenu.VERIFY_ARTICLE_LABEL));
        assertTrue(printed.contains("8. " + ReviewerMenu.CATEGORIES_LABEL));
        assertTrue(printed.contains("9. " + ReviewerMenu.SUMMARY_LABEL));
        assertTrue(printed.contains("10. " + DeveloperMenu.CHANGE_PASSWORD_LABEL));
        assertTrue(printed.contains("11. " + DeveloperMenu.SIGN_OUT_LABEL));
        assertFalse(printed.contains("View all users"));
        assertFalse(printed.contains("Change user role"));
        assertFalse(printed.contains("Manage categories"));
        assertFalse(printed.contains("Rename"));
        assertFalse(printed.contains("Delete"));
    }

    @Test
    void selectingCreateArticleSavesTheArticleAsTheSignedInReviewer() {
        ScriptedConsoleIO console = consoleForCreateThenSignOut();
        SessionContext session = signedInSession(reviewer());
        WiredArticles wired = wiredArticles();
        ReviewerMenu menu = reviewerMenu(console, session, wired);

        menu.show();

        Article saved = wired.articles.findById(1).orElseThrow();
        assertEquals(reviewer(), saved.author());
        assertEquals("Nightly batch deadlock", saved.title());
        assertTrue(console.capturedOutput().contains(CreateArticleFlow.SAVED_PREFIX + saved.id()));
    }

    @Test
    void reviewerRemainsInTheMenuAfterCreatingAnArticle() {
        ScriptedConsoleIO console = consoleForCreateThenSignOut();
        SessionContext session = signedInSession(reviewer());
        ReviewerMenu menu = reviewerMenu(console, session, wiredArticles());

        menu.show();

        String printed = console.capturedOutput();
        assertEquals(2, countOccurrences(printed, ReviewerMenu.TITLE));
        assertFalse(session.isSignedIn());
    }

    @Test
    void reviewerRetainsInheritedDeveloperMenuOperations() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(SIGN_OUT_OPTION);
        SessionContext session = signedInSession(reviewer());
        ReviewerMenu menu = reviewerMenu(console, session, wiredArticles());

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("1. " + DeveloperMenu.SEARCH_ARTICLES_LABEL));
        assertTrue(printed.contains("2. " + DeveloperMenu.CREATE_ARTICLE_LABEL));
        assertTrue(printed.contains("3. " + DeveloperMenu.OPEN_ARTICLE_LABEL));
        assertTrue(printed.contains("4. " + DeveloperMenu.MY_ARTICLES_LABEL));
        assertTrue(printed.contains("5. " + DeveloperMenu.FREQUENT_PROBLEMS_LABEL));
        assertTrue(printed.contains("6. " + ReviewerMenu.REVIEW_QUEUE_LABEL));
        assertTrue(printed.contains("7. " + ReviewerMenu.VERIFY_ARTICLE_LABEL));
        assertTrue(printed.contains("8. " + ReviewerMenu.CATEGORIES_LABEL));
        assertTrue(printed.contains("9. " + ReviewerMenu.SUMMARY_LABEL));
        assertTrue(printed.contains("10. " + DeveloperMenu.CHANGE_PASSWORD_LABEL));
        assertTrue(printed.contains("11. " + DeveloperMenu.SIGN_OUT_LABEL));
        assertFalse(session.isSignedIn());
    }

    @Test
    void inheritedSearchArticlesFindsAnArticleAndReturnsToTheMenu() {
        WiredArticles wired = wiredArticles();
        Article saved = wired.service.createArticle(
                reviewer(), ArticleCreationFixtures.completeDraft(wired.sql.id()));
        ScriptedConsoleIO console =
                new ScriptedConsoleIO(SEARCH_ARTICLES_OPTION, "deadlock", "", "", "", "", SIGN_OUT_OPTION);
        SessionContext session = signedInSession(reviewer());
        ReviewerMenu menu = reviewerMenu(console, session, wired, matchingSearchFlow(console, saved));

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(saved.title()));
        assertTrue(printed.contains("SQL"));
        assertTrue(printed.contains("UNVERIFIED"));
        assertEquals(2, countOccurrences(printed, ReviewerMenu.TITLE));
        assertFalse(session.isSignedIn());
    }

    @Test
    void inheritedOpenArticleByIdOpensTheArticleAndReturnsToTheMenu() {
        WiredArticles wired = wiredArticles();
        Article saved = wired.service.createArticle(
                reviewer(), ArticleCreationFixtures.completeDraft(wired.sql.id()));
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                OPEN_ARTICLE_OPTION, String.valueOf(saved.id()), BACK_OPTION, SIGN_OUT_OPTION);
        SessionContext session = signedInSession(reviewer());
        ReviewerMenu menu = reviewerMenu(console, session, wired);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Article #" + saved.id() + ": " + saved.title()));
        assertEquals(2, countOccurrences(printed, ReviewerMenu.TITLE));
        assertFalse(session.isSignedIn());
    }

    @Test
    void selectingReviewQueuePrintsTheQueueAndReturnsToTheMenu() {
        WiredArticles wired = wiredArticles();
        Article saved = wired.service.createArticle(
                reviewer(), ArticleCreationFixtures.completeDraft(wired.sql.id()));
        ScriptedConsoleIO console = new ScriptedConsoleIO(REVIEW_QUEUE_OPTION, "", SIGN_OUT_OPTION);
        SessionContext session = signedInSession(reviewer());
        ReviewerMenu menu = reviewerMenu(console, session, wired);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(ReviewQueueFlow.HEADING));
        assertTrue(printed.contains(saved.title()));
        assertEquals(2, countOccurrences(printed, ReviewerMenu.TITLE));
        assertFalse(session.isSignedIn());
    }

    @Test
    void selectingVerifyArticleVerifiesADevelopersArticleAndReturnsToTheMenu() {
        WiredArticles wired = wiredArticles();
        User developer = ArticleCreationFixtures.user(1, "alice", Role.DEVELOPER);
        Article saved = wired.service.createArticle(
                developer, ArticleCreationFixtures.completeDraft(wired.sql.id()));
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                VERIFY_ARTICLE_OPTION, String.valueOf(saved.id()), "1", "Checked on 3.2", "n", SIGN_OUT_OPTION);
        SessionContext session = signedInSession(reviewer());
        ReviewerMenu menu = reviewerMenu(console, session, wired);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Article " + saved.id() + " marked VERIFIED."));
        assertEquals(VerificationStatus.VERIFIED, wired.articles.findById(saved.id()).orElseThrow().status());
        assertEquals("Checked on 3.2", wired.verifications.findLatest(saved.id()).orElseThrow().note());
        assertEquals(2, countOccurrences(printed, ReviewerMenu.TITLE));
        assertFalse(session.isSignedIn());
    }

    @Test
    void selectingCategoriesAddsCategoryAndReturnsToMenu() {
        WiredArticles wired = wiredArticles();
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                CATEGORIES_OPTION, ADD_CATEGORY_OPTION, " Rust ", CATEGORIES_BACK_OPTION, SIGN_OUT_OPTION);
        SessionContext session = signedInSession(reviewer());
        ReviewerMenu menu = reviewerMenu(console, session, wired);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Category added: Rust."));
        assertEquals("Rust", wired.categories.findByName("Rust").orElseThrow().name());
        assertEquals(2, countOccurrences(printed, ReviewerMenu.TITLE));
        assertFalse(session.isSignedIn());
    }

    @Test
    void selectingSummaryPrintsKnowledgeBaseSummaryAndReturnsToMenu() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(SUMMARY_OPTION, SIGN_OUT_OPTION);
        SessionContext session = signedInSession(reviewer());
        ReviewerMenu menu = reviewerMenu(console, session, wiredArticles());

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(SummaryFlow.HEADING));
        assertTrue(printed.contains("Total articles: 0"));
        assertTrue(printed.contains(SummaryFlow.NO_ENCOUNTERS_MESSAGE));
        assertEquals(2, countOccurrences(printed, ReviewerMenu.TITLE));
        assertFalse(session.isSignedIn());
    }

    @Test
    void reviewerSignOutClearsTheSession() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(SIGN_OUT_OPTION);
        SessionContext session = signedInSession(reviewer());
        ReviewerMenu menu = reviewerMenu(console, session, wiredArticles());

        menu.show();

        assertFalse(session.isSignedIn());
        assertTrue(session.getCurrentUser().isEmpty());
    }

    private static ReviewerMenu reviewerMenu(
            ScriptedConsoleIO console, SessionContext session, WiredArticles wired) {
        return reviewerMenu(console, session, wired, searchFlow(console));
    }

    private static ReviewerMenu reviewerMenu(
            ScriptedConsoleIO console, SessionContext session, WiredArticles wired, SearchFlow searchFlow) {
        AuthService authService = authService(session);
        return new ReviewerMenu(
                console,
                authService,
                reviewer(),
                authoringFlows(console, wired, searchFlow),
                reviewerFlows(console, wired),
                new ChangePasswordFlow(console, authService));
    }

    private static AuthoringFlows authoringFlows(
            ScriptedConsoleIO console, WiredArticles wired, SearchFlow searchFlow) {
        return new AuthoringFlows(
                searchFlow,
                new CreateArticleFlow(
                        console, wired.service, new CategoryService(new AccessPolicy(), wired.categories)),
                new OpenArticleFlow(
                        console,
                        wired.service,
                        new ArticleView(),
                        new EditArticleFlow(console, wired.service),
                        new VersionHistoryFlow(console, wired.service),
                        wired.ratingService,
                        wired.encounterService),
                new MyArticlesFlow(console, wired.service, openArticleFlow(console, wired)),
                new FrequentProblemsFlow(
                        console,
                        wired.encounterService,
                        new CategoryService(new AccessPolicy(), wired.categories)));
    }

    private static ReviewerFlows reviewerFlows(ScriptedConsoleIO console, WiredArticles wired) {
        return new ReviewerFlows(
                reviewQueueFlow(console, wired),
                verifyArticleFlow(console, wired),
                new CategoriesFlow(console, new CategoryService(new AccessPolicy(), wired.categories)),
                summaryFlow(console));
    }

    private static OpenArticleFlow openArticleFlow(ScriptedConsoleIO console, WiredArticles wired) {
        return new OpenArticleFlow(
                console,
                wired.service,
                new ArticleView(),
                new EditArticleFlow(console, wired.service),
                new VersionHistoryFlow(console, wired.service),
                wired.ratingService,
                wired.encounterService);
    }

    private static ReviewQueueFlow reviewQueueFlow(ScriptedConsoleIO console, WiredArticles wired) {
        return new ReviewQueueFlow(console, verificationService(wired), verifyArticleFlow(console, wired));
    }

    private static VerifyArticleFlow verifyArticleFlow(ScriptedConsoleIO console, WiredArticles wired) {
        return new VerifyArticleFlow(console, wired.service, verificationService(wired), new ArticleView());
    }

    private static VerificationService verificationService(WiredArticles wired) {
        return new VerificationService(
                new AccessPolicy(), wired.articles, wired.verifications, wired.transactions);
    }

    private static SummaryFlow summaryFlow(ScriptedConsoleIO console) {
        return new SummaryFlow(
                console,
                new ReportService(new AccessPolicy(), new InMemoryReportRepository(new InMemoryStore())));
    }

    private static SearchFlow searchFlow(ScriptedConsoleIO console) {
        WiredArticles wired = wiredArticles();
        return new SearchFlow(
                console,
                new SearchService(new AccessPolicy(), new EmptySearchRepository()),
                new CategoryService(new AccessPolicy(), new InMemoryCategoryRepository()),
                openArticleFlow(console, wired));
    }

    private static SearchFlow matchingSearchFlow(ScriptedConsoleIO console, Article article) {
        WiredArticles wired = wiredArticles();
        ArticleSummary match = new ArticleSummary(
                article.id(),
                article.title(),
                article.category().name(),
                article.status(),
                Optional.empty(),
                0,
                0);
        return new SearchFlow(
                console,
                new SearchService(new AccessPolicy(), new FixedSearchRepository(List.of(match))),
                new CategoryService(new AccessPolicy(), new InMemoryCategoryRepository()),
                openArticleFlow(console, wired));
    }

    private static ScriptedConsoleIO consoleForCreateThenSignOut() {
        List<String> inputs = new ArrayList<>();
        inputs.add(CREATE_ARTICLE_OPTION);
        inputs.addAll(completeArticleInputs());
        inputs.add(SIGN_OUT_OPTION);
        return new ScriptedConsoleIO(inputs.toArray(String[]::new));
    }

    private static List<String> completeArticleInputs() {
        return List.of(
                "Nightly batch deadlock",
                "1",
                "Two updates wait on each other.",
                "PostgreSQL 16",
                "Lock order differs between jobs.",
                "Lock the parent row first.",
                "deadlock",
                "",
                "Lock tables in a fixed order",
                "Acquire locks from parent to child.",
                "n",
                "n");
    }

    private static SessionContext signedInSession(User user) {
        SessionContext session = new SessionContext();
        session.login(user);
        return session;
    }

    private static AuthService authService(SessionContext session) {
        return new AuthService(new InMemoryUserRepository(), new UnusedPasswordHasher(), session);
    }

    private static WiredArticles wiredArticles() {
        return ArticleCreationFixtures.wiredArticles();
    }

    private static User reviewer() {
        return ArticleCreationFixtures.user(2, "rita", Role.REVIEWER);
    }

    private static int countOccurrences(String text, String fragment) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(fragment, index)) >= 0) {
            count++;
            index += fragment.length();
        }
        return count;
    }

    private static final class UnusedPasswordHasher implements PasswordHasher {

        @Override
        public String hash(char[] password) {
            return "hashed-password-value";
        }

        @Override
        public boolean matches(char[] password, String encodedHash) {
            return false;
        }
    }

    private static final class EmptySearchRepository implements SearchRepository {

        @Override
        public List<ArticleSummary> search(SearchCriteria criteria) {
            return List.of();
        }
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
}
