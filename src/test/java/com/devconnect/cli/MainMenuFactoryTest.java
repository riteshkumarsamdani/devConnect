package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.memory.InMemoryUserRepository;
import com.devconnect.service.AuthService;
import com.devconnect.service.PasswordHasher;
import com.devconnect.service.SessionContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MainMenuFactoryTest {

    private static final String SIGN_OUT_OPTION = "1";

    private MainMenuFactory factory;

    @BeforeEach
    void setUp() {
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        factory = new MainMenuFactory(console, authService(new SessionContext()));
    }

    @Test
    void developerReceivesDeveloperMenu() {
        Menu menu = factory.forUser(user(Role.DEVELOPER));

        assertInstanceOf(DeveloperMenu.class, menu);
        assertFalse(menu instanceof ReviewerMenu);
    }

    @Test
    void reviewerReceivesReviewerMenu() {
        Menu menu = factory.forUser(user(Role.REVIEWER));

        assertInstanceOf(ReviewerMenu.class, menu);
        assertInstanceOf(DeveloperMenu.class, menu);
    }

    @Test
    void adminReceivesAdminMenu() {
        Menu menu = factory.forUser(user(Role.ADMIN));

        assertInstanceOf(AdminMenu.class, menu);
        assertFalse(menu instanceof DeveloperMenu);
    }

    @Test
    void nullUserIsRejected() {
        ValidationException exception = assertThrows(ValidationException.class, () -> factory.forUser(null));

        assertEquals(MainMenuFactory.USER_REQUIRED, exception.getMessage());
    }

    @Test
    void developerMenuOmitsCategoryAndAdministrationOptions() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(SIGN_OUT_OPTION);
        MainMenuFactory menuFactory = new MainMenuFactory(console, authService(new SessionContext()));

        menuFactory.forUser(user(Role.DEVELOPER)).show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(DeveloperMenu.TITLE));
        assertFalse(printed.contains("Categories"));
        assertFalse(printed.contains("Manage categories"));
        assertFalse(printed.contains("View all users"));
        assertFalse(printed.contains("Review unverified"));
    }

    @Test
    void adminMenuOmitsAuthoringOptions() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(SIGN_OUT_OPTION);
        MainMenuFactory menuFactory = new MainMenuFactory(console, authService(new SessionContext()));

        menuFactory.forUser(user(Role.ADMIN)).show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(AdminMenu.TITLE));
        assertFalse(printed.contains("Create article"));
        assertFalse(printed.contains("Edit"));
        assertFalse(printed.contains("Verify"));
        assertFalse(printed.contains("Rate"));
        assertFalse(printed.contains("encounter"));
    }

    private static AuthService authService(SessionContext session) {
        return new AuthService(new InMemoryUserRepository(), new UnusedPasswordHasher(), session);
    }

    private static User user(Role role) {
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
