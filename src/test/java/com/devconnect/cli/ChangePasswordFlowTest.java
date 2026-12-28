package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.exception.AuthenticationException;
import com.devconnect.repository.memory.InMemoryUserRepository;
import com.devconnect.service.AuthService;
import com.devconnect.service.PasswordHasher;
import com.devconnect.service.SessionContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ChangePasswordFlowTest {

    private static final String CURRENT_PASSWORD = "correct-horse";
    private static final String NEW_PASSWORD = "new-correct-horse";

    private InMemoryUserRepository users;
    private MappingPasswordHasher hasher;
    private SessionContext session;
    private AuthService authService;
    private User developer;

    @BeforeEach
    void setUp() {
        users = new InMemoryUserRepository();
        hasher = new MappingPasswordHasher();
        session = new SessionContext();
        authService = new AuthService(users, hasher, session);
        developer = users.save(new User(
                0,
                "Alice Dev",
                "alice",
                "alice@devconnect.local",
                hasher.hash(CURRENT_PASSWORD.toCharArray()),
                Role.DEVELOPER,
                true));
        session.login(developer);
    }

    @Test
    void changesPasswordAndKeepsTheUserSignedIn() {
        ScriptedConsoleIO console =
                new ScriptedConsoleIO(CURRENT_PASSWORD, NEW_PASSWORD, NEW_PASSWORD);
        ChangePasswordFlow flow = new ChangePasswordFlow(console, authService);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(ChangePasswordFlow.HEADING));
        assertTrue(printed.contains(ChangePasswordFlow.SUCCESS_MESSAGE));
        assertTrue(session.isSignedIn());
        assertFalse(printed.contains(CURRENT_PASSWORD));
        assertFalse(printed.contains(NEW_PASSWORD));
        authService.logout();
        assertThrows(AuthenticationException.class, () -> authService.login("alice", CURRENT_PASSWORD.toCharArray()));
        assertEquals(developer.id(), authService.login("alice", NEW_PASSWORD.toCharArray()).id());
    }

    @Test
    void wrongCurrentPasswordPrintsErrorWithoutChangingTheHash() {
        String originalHash = users.findById(developer.id()).orElseThrow().passwordHash();
        ScriptedConsoleIO console =
                new ScriptedConsoleIO("wrong-password", NEW_PASSWORD, NEW_PASSWORD);
        ChangePasswordFlow flow = new ChangePasswordFlow(console, authService);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Current password is incorrect."));
        assertFalse(printed.contains(ChangePasswordFlow.SUCCESS_MESSAGE));
        assertEquals(originalHash, users.findById(developer.id()).orElseThrow().passwordHash());
        assertFalse(printed.contains(CURRENT_PASSWORD));
        assertFalse(printed.contains(NEW_PASSWORD));
        assertFalse(printed.contains("wrong-password"));
        assertFalse(printed.contains(originalHash));
        assertTrue(session.isSignedIn());
    }

    @Test
    void mismatchedConfirmationRepromptsBothNewPasswordPrompts() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                CURRENT_PASSWORD, NEW_PASSWORD, "other-password", NEW_PASSWORD, NEW_PASSWORD);
        ChangePasswordFlow flow = new ChangePasswordFlow(console, authService);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(PasswordPrompt.PASSWORDS_DO_NOT_MATCH));
        assertTrue(printed.contains(ChangePasswordFlow.SUCCESS_MESSAGE));
        authService.logout();
        assertEquals(developer.id(), authService.login("alice", NEW_PASSWORD.toCharArray()).id());
        assertFalse(printed.contains(CURRENT_PASSWORD));
        assertFalse(printed.contains(NEW_PASSWORD));
        assertFalse(printed.contains("other-password"));
    }

    @Test
    void cancelAbortsWithoutChangingTheHash() {
        String originalHash = users.findById(developer.id()).orElseThrow().passwordHash();
        ScriptedConsoleIO console = new ScriptedConsoleIO("/cancel");
        ChangePasswordFlow flow = new ChangePasswordFlow(console, authService);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(InputCancel.CANCELLED_MESSAGE));
        assertFalse(printed.contains(ChangePasswordFlow.SUCCESS_MESSAGE));
        assertEquals(originalHash, users.findById(developer.id()).orElseThrow().passwordHash());
        assertTrue(session.isSignedIn());
    }

    @Test
    void capturedOutputNeverContainsPasswordsOrHashes() {
        String originalHash = users.findById(developer.id()).orElseThrow().passwordHash();
        ScriptedConsoleIO console =
                new ScriptedConsoleIO(CURRENT_PASSWORD, NEW_PASSWORD, NEW_PASSWORD);
        ChangePasswordFlow flow = new ChangePasswordFlow(console, authService);

        flow.run(developer);

        String printed = console.capturedOutput();
        String updatedHash = users.findById(developer.id()).orElseThrow().passwordHash();
        assertFalse(printed.contains(CURRENT_PASSWORD));
        assertFalse(printed.contains(NEW_PASSWORD));
        assertFalse(printed.contains(originalHash));
        assertFalse(printed.contains(updatedHash));
    }

    private static final class MappingPasswordHasher implements PasswordHasher {

        @Override
        public String hash(char[] password) {
            return "encoded-" + Integer.toHexString(java.util.Arrays.hashCode(password)) + "-" + password.length;
        }

        @Override
        public boolean matches(char[] password, String encodedHash) {
            return password != null && hash(password).equals(encodedHash);
        }
    }
}
