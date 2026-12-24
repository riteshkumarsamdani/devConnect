package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.repository.memory.InMemoryUserRepository;
import com.devconnect.service.ArticleCreationFixtures;
import com.devconnect.service.AuthService;
import com.devconnect.service.PasswordHasher;
import com.devconnect.service.SessionContext;
import org.junit.jupiter.api.Test;

class RoleMenuTest {

    private static final String DEVELOPER_SIGN_OUT_OPTION = "3";
    private static final String ADMIN_SIGN_OUT_OPTION = "1";

    @Test
    void developerMenuShowsDeveloperOperationsOnly() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(DEVELOPER_SIGN_OUT_OPTION);
        SessionContext session = signedInSession(Role.DEVELOPER);
        DeveloperMenu menu = new DeveloperMenu(
                console,
                authService(session),
                signedInUser(Role.DEVELOPER),
                createArticleFlow(console),
                openArticleFlow(console));

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(DeveloperMenu.TITLE));
        assertTrue(printed.contains("1. " + DeveloperMenu.CREATE_ARTICLE_LABEL));
        assertTrue(printed.contains("2. " + DeveloperMenu.OPEN_ARTICLE_LABEL));
        assertTrue(printed.contains("3. " + DeveloperMenu.SIGN_OUT_LABEL));
        assertFalse(printed.contains("Review unverified"));
        assertFalse(printed.contains("Categories"));
        assertFalse(printed.contains("View all users"));
        assertFalse(printed.contains("Manage categories"));
        assertFalse(printed.contains(AdminMenu.TITLE));
        assertFalse(session.isSignedIn());
    }

    @Test
    void reviewerMenuIncludesDeveloperAndReviewerOperations() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(DEVELOPER_SIGN_OUT_OPTION);
        SessionContext session = signedInSession(Role.REVIEWER);
        ReviewerMenu menu = new ReviewerMenu(
                console,
                authService(session),
                signedInUser(Role.REVIEWER),
                createArticleFlow(console),
                openArticleFlow(console));

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(ReviewerMenu.TITLE));
        assertTrue(printed.contains("1. " + DeveloperMenu.CREATE_ARTICLE_LABEL));
        assertTrue(printed.contains("2. " + DeveloperMenu.OPEN_ARTICLE_LABEL));
        assertTrue(printed.contains("3. " + DeveloperMenu.SIGN_OUT_LABEL));
        assertFalse(printed.contains("View all users"));
        assertFalse(printed.contains("Change user role"));
        assertFalse(printed.contains(AdminMenu.TITLE));
        assertFalse(session.isSignedIn());
    }

    @Test
    void adminMenuContainsAdministrationOperationsOnly() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(ADMIN_SIGN_OUT_OPTION);
        SessionContext session = signedInSession(Role.ADMIN);
        AdminMenu menu = new AdminMenu(console, authService(session), signedInUser(Role.ADMIN));

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(AdminMenu.TITLE));
        assertTrue(printed.contains("1. " + AdminMenu.SIGN_OUT_LABEL));
        assertFalse(printed.contains(DeveloperMenu.TITLE));
        assertFalse(printed.contains("Create article"));
        assertFalse(printed.contains("Open article by id"));
        assertFalse(printed.contains("Edit article"));
        assertFalse(printed.contains("Verify"));
        assertFalse(printed.contains("Rate"));
        assertFalse(printed.contains("encounter"));
        assertFalse(printed.contains("Review unverified"));
        assertFalse(session.isSignedIn());
    }

    @Test
    void developerSignOutClearsTheSession() {
        assertSignOutClearsSession(Role.DEVELOPER);
    }

    @Test
    void reviewerSignOutClearsTheSession() {
        assertSignOutClearsSession(Role.REVIEWER);
    }

    @Test
    void adminSignOutClearsTheSession() {
        assertSignOutClearsSession(Role.ADMIN);
    }

    private static void assertSignOutClearsSession(Role role) {
        String signOutOption = role == Role.ADMIN ? ADMIN_SIGN_OUT_OPTION : DEVELOPER_SIGN_OUT_OPTION;
        ScriptedConsoleIO console = new ScriptedConsoleIO(signOutOption);
        SessionContext session = signedInSession(role);
        menuFor(console, session, role).show();

        assertFalse(session.isSignedIn());
        assertTrue(session.getCurrentUser().isEmpty());
    }

    private static Menu menuFor(ScriptedConsoleIO console, SessionContext session, Role role) {
        AuthService authService = authService(session);
        User user = signedInUser(role);
        return switch (role) {
            case DEVELOPER -> new DeveloperMenu(
                    console, authService, user, createArticleFlow(console), openArticleFlow(console));
            case REVIEWER -> new ReviewerMenu(
                    console, authService, user, createArticleFlow(console), openArticleFlow(console));
            case ADMIN -> new AdminMenu(console, authService, user);
        };
    }

    private static SessionContext signedInSession(Role role) {
        SessionContext session = new SessionContext();
        session.login(signedInUser(role));
        return session;
    }

    private static AuthService authService(SessionContext session) {
        return new AuthService(new InMemoryUserRepository(), new UnusedPasswordHasher(), session);
    }

    private static CreateArticleFlow createArticleFlow(ConsoleIO console) {
        ArticleCreationFixtures.WiredArticles wired = ArticleCreationFixtures.wiredArticles();
        return new CreateArticleFlow(console, wired.service, wired.categories);
    }

    private static OpenArticleFlow openArticleFlow(ConsoleIO console) {
        ArticleCreationFixtures.WiredArticles wired = ArticleCreationFixtures.wiredArticles();
        return new OpenArticleFlow(console, wired.service, new ArticleView());
    }

    private static User signedInUser(Role role) {
        return new User(1, "Pat Example", "pat", "pat@devconnect.local", "stored-hash", role, true);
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
