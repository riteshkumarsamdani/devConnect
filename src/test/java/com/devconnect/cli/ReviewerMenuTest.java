package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Article;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.repository.memory.InMemoryUserRepository;
import com.devconnect.service.ArticleCreationFixtures;
import com.devconnect.service.ArticleCreationFixtures.WiredArticles;
import com.devconnect.service.AuthService;
import com.devconnect.service.PasswordHasher;
import com.devconnect.service.SessionContext;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReviewerMenuTest {

    private static final String CREATE_ARTICLE_OPTION = "1";
    private static final String OPEN_ARTICLE_OPTION = "2";
    private static final String SIGN_OUT_OPTION = "3";
    private static final String BACK_OPTION = "1";

    @Test
    void reviewerMenuDisplaysTheCreateArticleOption() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(SIGN_OUT_OPTION);
        SessionContext session = signedInSession(reviewer());
        ReviewerMenu menu = reviewerMenu(console, session, wiredArticles());

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(ReviewerMenu.TITLE));
        assertTrue(printed.contains("1. " + DeveloperMenu.CREATE_ARTICLE_LABEL));
        assertTrue(printed.contains("2. " + DeveloperMenu.OPEN_ARTICLE_LABEL));
        assertTrue(printed.contains("3. " + DeveloperMenu.SIGN_OUT_LABEL));
        assertFalse(printed.contains("View all users"));
        assertFalse(printed.contains("Change user role"));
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
        assertTrue(printed.contains("1. " + DeveloperMenu.CREATE_ARTICLE_LABEL));
        assertTrue(printed.contains("2. " + DeveloperMenu.OPEN_ARTICLE_LABEL));
        assertTrue(printed.contains("3. " + DeveloperMenu.SIGN_OUT_LABEL));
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
        return new ReviewerMenu(
                console,
                authService(session),
                reviewer(),
                new CreateArticleFlow(console, wired.service, wired.categories),
                new OpenArticleFlow(console, wired.service, new ArticleView()));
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
}
