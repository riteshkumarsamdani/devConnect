package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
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
import com.devconnect.service.SearchService;
import com.devconnect.service.SessionContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class DeveloperMenuTest {

    private static final String SEARCH_ARTICLES_OPTION = "1";
    private static final String CREATE_ARTICLE_OPTION = "2";
    private static final String OPEN_ARTICLE_OPTION = "3";
    private static final String MY_ARTICLES_OPTION = "4";
    private static final String FREQUENT_PROBLEMS_OPTION = "5";
    private static final String CHANGE_PASSWORD_OPTION = "6";
    private static final String SIGN_OUT_OPTION = "7";
    private static final String BACK_OPTION = "5";

    @Test
    void developerMenuDisplaysTheCreateArticleOption() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(SIGN_OUT_OPTION);
        SessionContext session = signedInSession(developer());
        DeveloperMenu menu = developerMenu(console, session, wiredArticles());

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(DeveloperMenu.TITLE));
        assertTrue(printed.contains("1. " + DeveloperMenu.SEARCH_ARTICLES_LABEL));
        assertTrue(printed.contains("2. " + DeveloperMenu.CREATE_ARTICLE_LABEL));
        assertTrue(printed.contains("3. " + DeveloperMenu.OPEN_ARTICLE_LABEL));
        assertTrue(printed.contains("4. " + DeveloperMenu.MY_ARTICLES_LABEL));
        assertTrue(printed.contains("5. " + DeveloperMenu.FREQUENT_PROBLEMS_LABEL));
        assertTrue(printed.contains("6. " + DeveloperMenu.CHANGE_PASSWORD_LABEL));
        assertTrue(printed.contains("7. " + DeveloperMenu.SIGN_OUT_LABEL));
        assertFalse(printed.contains("Review unverified"));
        assertFalse(printed.contains("Knowledge-base summary"));
        assertFalse(printed.contains("View all users"));
    }

    @Test
    void selectingCreateArticleSavesTheArticleAsTheSignedInDeveloper() {
        ScriptedConsoleIO console = consoleForCreateThenSignOut();
        SessionContext session = signedInSession(developer());
        WiredArticles wired = wiredArticles();
        DeveloperMenu menu = developerMenu(console, session, wired);

        menu.show();

        Article saved = wired.articles.findById(1).orElseThrow();
        assertEquals(developer(), saved.author());
        assertEquals("Nightly batch deadlock", saved.title());
        assertTrue(console.capturedOutput().contains(CreateArticleFlow.SAVED_PREFIX + saved.id()));
    }

    @Test
    void developerRemainsInTheMenuAfterCreatingAnArticle() {
        ScriptedConsoleIO console = consoleForCreateThenSignOut();
        SessionContext session = signedInSession(developer());
        DeveloperMenu menu = developerMenu(console, session, wiredArticles());

        menu.show();

        String printed = console.capturedOutput();
        assertEquals(2, countOccurrences(printed, DeveloperMenu.TITLE));
        assertFalse(session.isSignedIn());
    }

    @Test
    void selectingSearchArticlesFindsAnArticleAndReturnsToTheMenu() {
        WiredArticles wired = wiredArticles();
        Article saved = wired.service.createArticle(
                developer(), ArticleCreationFixtures.completeDraft(wired.sql.id()));
        ScriptedConsoleIO console =
                new ScriptedConsoleIO(SEARCH_ARTICLES_OPTION, "deadlock", "", "", "", "", SIGN_OUT_OPTION);
        SessionContext session = signedInSession(developer());
        DeveloperMenu menu = developerMenu(console, session, wired, matchingSearchFlow(console, saved));

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(saved.title()));
        assertTrue(printed.contains("SQL"));
        assertTrue(printed.contains("UNVERIFIED"));
        assertEquals(2, countOccurrences(printed, DeveloperMenu.TITLE));
        assertFalse(session.isSignedIn());
    }

    @Test
    void selectingOpenArticleByIdOpensTheArticleAndReturnsToTheMenu() {
        WiredArticles wired = wiredArticles();
        Article saved = wired.service.createArticle(
                developer(), ArticleCreationFixtures.completeDraft(wired.sql.id()));
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                OPEN_ARTICLE_OPTION, String.valueOf(saved.id()), BACK_OPTION, SIGN_OUT_OPTION);
        SessionContext session = signedInSession(developer());
        DeveloperMenu menu = developerMenu(console, session, wired);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Article #" + saved.id() + ": " + saved.title()));
        assertEquals(2, countOccurrences(printed, DeveloperMenu.TITLE));
        assertFalse(session.isSignedIn());
    }

    @Test
    void selectingMyArticlesPrintsAuthoredArticlesAndReturnsToMenu() {
        WiredArticles wired = wiredArticles();
        Article saved = wired.service.createArticle(
                developer(), ArticleCreationFixtures.completeDraft(wired.sql.id()));
        ScriptedConsoleIO console = new ScriptedConsoleIO(MY_ARTICLES_OPTION, "", SIGN_OUT_OPTION);
        SessionContext session = signedInSession(developer());
        DeveloperMenu menu = developerMenu(console, session, wired);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(MyArticlesFlow.HEADING));
        assertTrue(printed.contains(saved.title()));
        assertEquals(2, countOccurrences(printed, DeveloperMenu.TITLE));
        assertFalse(session.isSignedIn());
    }

    @Test
    void selectingFrequentProblemsPrintsRankedRowsAndReturnsToMenu() {
        WiredArticles wired = wiredArticles();
        Article saved = wired.service.createArticle(
                developer(), ArticleCreationFixtures.completeDraft(wired.sql.id()));
        wired.encounterService.logEncounter(saved.id(), ArticleCreationFixtures.user(4, "bob", Role.DEVELOPER));
        ScriptedConsoleIO console = new ScriptedConsoleIO(FREQUENT_PROBLEMS_OPTION, "", SIGN_OUT_OPTION);
        SessionContext session = signedInSession(developer());
        DeveloperMenu menu = developerMenu(console, session, wired);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(FrequentProblemsFlow.HEADING));
        assertTrue(printed.contains("Title"));
        assertTrue(printed.contains("Encounters"));
        assertTrue(printed.contains(saved.title()));
        assertEquals(2, countOccurrences(printed, DeveloperMenu.TITLE));
        assertFalse(session.isSignedIn());
    }

    @Test
    void developerSignOutClearsTheSession() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(SIGN_OUT_OPTION);
        SessionContext session = signedInSession(developer());
        DeveloperMenu menu = developerMenu(console, session, wiredArticles());

        menu.show();

        assertFalse(session.isSignedIn());
        assertTrue(session.getCurrentUser().isEmpty());
    }

    private static DeveloperMenu developerMenu(
            ScriptedConsoleIO console, SessionContext session, WiredArticles wired) {
        User signedInUser = developer();
        return developerMenu(console, session, wired, searchFlow(console));
    }

    private static DeveloperMenu developerMenu(
            ScriptedConsoleIO console, SessionContext session, WiredArticles wired, SearchFlow searchFlow) {
        User signedInUser = developer();
        AuthService authService = authService(session);
        return new DeveloperMenu(
                console,
                authService,
                signedInUser,
                authoringFlows(console, wired, searchFlow),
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

    private static User developer() {
        return ArticleCreationFixtures.user(1, "alice", Role.DEVELOPER);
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
