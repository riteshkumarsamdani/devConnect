package com.devconnect.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.cli.MainMenuFactory;
import com.devconnect.cli.ScriptedConsoleIO;
import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.dto.RegistrationRequest;
import com.devconnect.infra.ConnectionProvider;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AppContextTest {

    private static final String PASSWORD = "correct-horse";

    @TempDir
    Path tempDirectory;

    @Test
    void initializeWiresAuthenticationAgainstTheSharedDatabase() {
        Path databaseFile = tempDirectory.resolve("app-context.db");

        try (AppContext context = new AppContext(new ConnectionProvider(databaseFile))) {
            context.initialize();
            User registered = context.authService().register(registrationRequest());
            User authenticated = context.authService().login("ada", PASSWORD.toCharArray());

            assertEquals(registered.id(), authenticated.id());
            assertEquals(Role.DEVELOPER, authenticated.role());
            assertTrue(context.session().isSignedIn());
            assertSame(authenticated, context.session().getCurrentUser().orElseThrow());
            assertNotNull(context.accessPolicy());
            assertNotNull(context.demoDataService());
            assertNotNull(context.articleService());
            assertNotNull(context.ratingService());
            assertNotNull(context.encounterService());
            assertNotNull(context.searchService());
            assertNotNull(context.verificationService());
            assertNotNull(context.userAdminService());
            assertNotNull(context.categoryService());
            assertNotNull(context.reportService());
            assertNotNull(context.searches());
            assertNotNull(context.reports());
            assertNotNull(context.transactionManager());
            assertNotNull(context.users());
            assertNotNull(context.categories());
            assertNotNull(context.tags());
            assertNotNull(context.articles());
            assertNotNull(context.articleVersions());
            assertNotNull(context.contributors());
            assertNotNull(context.verifications());
            assertNotNull(context.ratings());
            assertNotNull(context.encounters());
        }
    }

    @Test
    void mainMenuFactoryUsesTheSharedAuthServiceAndSession() {
        Path databaseFile = tempDirectory.resolve("app-context-menu.db");

        try (AppContext context = new AppContext(new ConnectionProvider(databaseFile))) {
            context.initialize();
            context.authService().register(registrationRequest());
            User signedInUser = context.authService().login("ada", PASSWORD.toCharArray());
            ScriptedConsoleIO console = new ScriptedConsoleIO("6");
            MainMenuFactory factory = context.mainMenuFactory(console);

            factory.forUser(signedInUser).show();

            assertTrue(console.capturedOutput().contains("Developer menu"));
            assertTrue(console.capturedOutput().contains("Search articles"));
            assertTrue(console.capturedOutput().contains("Create article"));
            assertTrue(console.capturedOutput().contains("Open article by id"));
            assertTrue(console.capturedOutput().contains("My articles"));
            assertTrue(console.capturedOutput().contains("Frequently encountered problems"));
            assertFalse(context.session().isSignedIn());
        }
    }

    private static RegistrationRequest registrationRequest() {
        return new RegistrationRequest("Ada Lovelace", "ada", "ada@devconnect.local", PASSWORD.toCharArray());
    }
}
