package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.exception.AuthenticationException;
import com.devconnect.repository.memory.InMemoryUserRepository;
import com.devconnect.service.AccessPolicy;
import com.devconnect.service.AuthService;
import com.devconnect.service.PasswordHasher;
import com.devconnect.service.SessionContext;
import com.devconnect.service.UserAdminService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ResetPasswordFlowTest {

    private static final String CURRENT_PASSWORD = "correct-horse";
    private static final String NEW_PASSWORD = "reset-horse";

    private InMemoryUserRepository users;
    private MappingPasswordHasher hasher;
    private AuthService authService;
    private UserAdminService userAdminService;
    private User admin;
    private User developer;

    @BeforeEach
    void setUp() {
        users = new InMemoryUserRepository();
        hasher = new MappingPasswordHasher();
        SessionContext session = new SessionContext();
        authService = new AuthService(users, hasher, session);
        userAdminService = new UserAdminService(new AccessPolicy(), users, hasher);
        admin = users.save(new User(
                0,
                "Ada Admin",
                "admin",
                "admin@devconnect.local",
                hasher.hash(CURRENT_PASSWORD.toCharArray()),
                Role.ADMIN,
                true));
        developer = users.save(new User(
                0,
                "Alice Dev",
                "alice",
                "alice@devconnect.local",
                hasher.hash(CURRENT_PASSWORD.toCharArray()),
                Role.DEVELOPER,
                true));
    }

    @Test
    void printsAlignedUsersWithoutHashesBeforeTheUserIdPrompt() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("");
        ResetPasswordFlow flow = resetPasswordFlow(console);

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(ResetPasswordFlow.HEADING));
        assertTrue(printed.contains("ID"));
        assertTrue(printed.contains(developer.username()));
        assertTrue(printed.contains(ResetPasswordFlow.USER_ID_PROMPT));
        assertFalse(printed.contains(hasher.hash(CURRENT_PASSWORD.toCharArray())));
        assertFalse(printed.contains(CURRENT_PASSWORD));
    }

    @Test
    void blankOrCancelReturnsWithoutChangingTheHash() {
        String originalHash = users.findById(developer.id()).orElseThrow().passwordHash();
        ScriptedConsoleIO blankConsole = new ScriptedConsoleIO("");
        resetPasswordFlow(blankConsole).run(admin);

        String blankPrinted = blankConsole.capturedOutput();
        assertTrue(blankPrinted.contains(ResetPasswordFlow.USER_ID_PROMPT));
        assertFalse(blankPrinted.contains("Password reset:"));
        assertEquals(originalHash, users.findById(developer.id()).orElseThrow().passwordHash());

        ScriptedConsoleIO cancelConsole = new ScriptedConsoleIO("/cancel");
        resetPasswordFlow(cancelConsole).run(admin);

        String cancelPrinted = cancelConsole.capturedOutput();
        assertTrue(cancelPrinted.contains(InputCancel.CANCELLED_MESSAGE));
        assertFalse(cancelPrinted.contains("Password reset:"));
        assertEquals(originalHash, users.findById(developer.id()).orElseThrow().passwordHash());
    }

    @Test
    void selfResetIsBlockedBeforeTheNewPasswordPrompt() {
        String originalHash = users.findById(admin.id()).orElseThrow().passwordHash();
        ScriptedConsoleIO console = new ScriptedConsoleIO(String.valueOf(admin.id()));
        ResetPasswordFlow flow = resetPasswordFlow(console);

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(ResetPasswordFlow.OWN_PASSWORD_RESET_REFUSED));
        assertFalse(printed.contains(ResetPasswordFlow.NEW_PASSWORD_PROMPT));
        assertEquals(originalHash, users.findById(admin.id()).orElseThrow().passwordHash());
        assertFalse(printed.contains(CURRENT_PASSWORD));
    }

    @Test
    void unknownUserIdPrintsNotFoundWithoutPasswordPrompt() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("99");
        ResetPasswordFlow flow = resetPasswordFlow(console);

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("User 99 was not found."));
        assertFalse(printed.contains(ResetPasswordFlow.NEW_PASSWORD_PROMPT));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void mismatchedConfirmationRepromptsBothPasswordPrompts() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                String.valueOf(developer.id()), NEW_PASSWORD, "other-password", NEW_PASSWORD, NEW_PASSWORD);
        ResetPasswordFlow flow = resetPasswordFlow(console);

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(PasswordPrompt.PASSWORDS_DO_NOT_MATCH));
        assertTrue(printed.contains("Password reset: alice."));
        assertThrows(
                AuthenticationException.class, () -> authService.login("alice", CURRENT_PASSWORD.toCharArray()));
        assertEquals(developer.id(), authService.login("alice", NEW_PASSWORD.toCharArray()).id());
        assertFalse(printed.contains(NEW_PASSWORD));
        assertFalse(printed.contains("other-password"));
    }

    @Test
    void resetsAnotherUsersPasswordAndPrintsTheUsername() {
        ScriptedConsoleIO console =
                new ScriptedConsoleIO(String.valueOf(developer.id()), NEW_PASSWORD, NEW_PASSWORD);
        ResetPasswordFlow flow = resetPasswordFlow(console);

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("User: " + developer.fullName() + " (" + developer.username() + ")"));
        assertTrue(printed.contains("Password reset: alice."));
        assertThrows(
                AuthenticationException.class, () -> authService.login("alice", CURRENT_PASSWORD.toCharArray()));
        assertEquals(developer.id(), authService.login("alice", NEW_PASSWORD.toCharArray()).id());
        assertFalse(printed.contains(CURRENT_PASSWORD));
        assertFalse(printed.contains(NEW_PASSWORD));
        assertFalse(printed.contains(users.findById(developer.id()).orElseThrow().passwordHash()));
    }

    @Test
    void nonAdminIsRefusedWithoutShowingTheUserTable() {
        String originalHash = users.findById(developer.id()).orElseThrow().passwordHash();
        ScriptedConsoleIO console = new ScriptedConsoleIO(String.valueOf(developer.id()), NEW_PASSWORD, NEW_PASSWORD);
        ResetPasswordFlow flow = resetPasswordFlow(console);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Admin permission is required."));
        assertFalse(printed.contains(ResetPasswordFlow.USER_ID_PROMPT));
        assertEquals(originalHash, users.findById(developer.id()).orElseThrow().passwordHash());
        assertFalse(printed.contains(CURRENT_PASSWORD));
        assertFalse(printed.contains(NEW_PASSWORD));
    }

    @Test
    void capturedOutputNeverContainsPasswordsOrHashes() {
        String originalHash = users.findById(developer.id()).orElseThrow().passwordHash();
        ScriptedConsoleIO console =
                new ScriptedConsoleIO(String.valueOf(developer.id()), NEW_PASSWORD, NEW_PASSWORD);
        resetPasswordFlow(console).run(admin);

        String printed = console.capturedOutput();
        String updatedHash = users.findById(developer.id()).orElseThrow().passwordHash();
        assertFalse(printed.contains(CURRENT_PASSWORD));
        assertFalse(printed.contains(NEW_PASSWORD));
        assertFalse(printed.contains(originalHash));
        assertFalse(printed.contains(updatedHash));
    }

    private ResetPasswordFlow resetPasswordFlow(ScriptedConsoleIO console) {
        return new ResetPasswordFlow(console, userAdminService, authService);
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
