package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.repository.memory.InMemoryUserRepository;
import com.devconnect.service.AccessPolicy;
import com.devconnect.service.PasswordHasher;
import com.devconnect.service.UserAdminService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ActivationFlowTest {

    private static final String SENTINEL_HASH = "secret-hash-value";

    private InMemoryUserRepository users;
    private User admin;
    private User developer;
    private User bob;

    @BeforeEach
    void setUp() {
        users = new InMemoryUserRepository();
        admin = saveUser("Ada Admin", "admin", "admin@devconnect.local", Role.ADMIN, true);
        developer = saveUser("Alice Dev", "alice", "alice@devconnect.local", Role.DEVELOPER, true);
        bob = saveUser("Bob Dev", "bob", "bob@devconnect.local", Role.DEVELOPER, true);
    }

    @Test
    void deactivatesActiveDeveloperAfterConfirmation() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(String.valueOf(bob.id()), "y");
        ActivationFlow flow = activationFlow(console);

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(ActivationFlow.HEADING));
        assertTrue(printed.contains("ID"));
        assertTrue(printed.contains(bob.username()));
        assertFalse(printed.contains(SENTINEL_HASH));
        assertTrue(printed.contains("User: " + bob.fullName() + " (" + bob.username() + ")"));
        assertTrue(printed.contains("Current status: Active"));
        assertTrue(printed.contains("Account updated: bob is now Deactivated."));
        assertFalse(users.findById(bob.id()).orElseThrow().active());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void reactivatesDeactivatedDeveloperAfterConfirmation() {
        users.updateActive(bob.id(), false);
        bob = bob.withActive(false);
        ScriptedConsoleIO console = new ScriptedConsoleIO(String.valueOf(bob.id()), "y");
        ActivationFlow flow = activationFlow(console);

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Current status: Deactivated"));
        assertTrue(printed.contains("Account updated: bob is now Active."));
        assertTrue(users.findById(bob.id()).orElseThrow().active());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void decliningConfirmationLeavesAccountUnchanged() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(String.valueOf(bob.id()), "n");
        ActivationFlow flow = activationFlow(console);

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(ActivationFlow.CANCELLED_MESSAGE));
        assertTrue(users.findById(bob.id()).orElseThrow().active());
        assertFalse(printed.contains("Account updated:"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void invalidConfirmationInputRepromptsBeforeUpdating() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(String.valueOf(bob.id()), "maybe", "y");
        ActivationFlow flow = activationFlow(console);

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(ActivationFlow.INVALID_YES_NO));
        assertTrue(printed.contains("Account updated: bob is now Deactivated."));
        assertFalse(users.findById(bob.id()).orElseThrow().active());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void unknownUserIdPrintsNotFoundWithoutConfirmationPromptOrStackTrace() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("99");
        ActivationFlow flow = activationFlow(console);

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("User 99 was not found."));
        assertFalse(printed.contains(ActivationFlow.DEACTIVATE_PROMPT));
        assertFalse(printed.contains(ActivationFlow.ACTIVATE_PROMPT));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void selfDeactivationPrintsRefusalWithoutStackTrace() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(String.valueOf(admin.id()), "y");
        ActivationFlow flow = activationFlow(console);

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("You cannot deactivate your own account"));
        assertTrue(users.findById(admin.id()).orElseThrow().active());
        assertFalse(printed.contains("Account updated:"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void lastActiveAdminDeactivationPrintsRefusalWithoutStackTrace() {
        User ann = saveUser("Ann Admin", "ann", "ann@devconnect.local", Role.ADMIN, true);
        User dan = saveUser("Dan Admin", "dan", "dan@devconnect.local", Role.ADMIN, false);
        users.updateRole(admin.id(), Role.DEVELOPER);
        ScriptedConsoleIO console = new ScriptedConsoleIO(String.valueOf(ann.id()), "y");
        ActivationFlow flow = activationFlow(console);

        flow.run(dan);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("The last active administrator cannot be deactivated"));
        assertTrue(users.findById(ann.id()).orElseThrow().active());
        assertFalse(printed.contains("Account updated:"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void blankOrCancelOnUserIdReturnsWithoutChangingActivation() {
        ScriptedConsoleIO blankConsole = new ScriptedConsoleIO("");
        ActivationFlow blankFlow = activationFlow(blankConsole);

        blankFlow.run(admin);

        String blankPrinted = blankConsole.capturedOutput();
        assertTrue(blankPrinted.contains(ActivationFlow.USER_ID_PROMPT));
        assertTrue(users.findById(bob.id()).orElseThrow().active());
        assertFalse(blankPrinted.contains("Account updated:"));
        assertFalse(blankPrinted.contains(SENTINEL_HASH));

        ScriptedConsoleIO cancelConsole = new ScriptedConsoleIO("/back");
        ActivationFlow cancelFlow = activationFlow(cancelConsole);

        cancelFlow.run(admin);

        String cancelPrinted = cancelConsole.capturedOutput();
        assertTrue(cancelPrinted.contains(InputCancel.CANCELLED_MESSAGE));
        assertTrue(users.findById(bob.id()).orElseThrow().active());
        assertFalse(cancelPrinted.contains("Account updated:"));
        assertFalse(cancelPrinted.contains("at com.devconnect"));
    }

    @Test
    void nonAdminPrintsAdminPermissionMessageWithoutConfirmationPromptOrStackTrace() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(String.valueOf(bob.id()), "y");
        ActivationFlow flow = activationFlow(console);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Admin permission is required."));
        assertFalse(printed.contains(ActivationFlow.DEACTIVATE_PROMPT));
        assertFalse(printed.contains(ActivationFlow.ACTIVATE_PROMPT));
        assertTrue(users.findById(bob.id()).orElseThrow().active());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
        assertEquals(Role.DEVELOPER, users.findById(bob.id()).orElseThrow().role());
    }

    private ActivationFlow activationFlow(ScriptedConsoleIO console) {
        return new ActivationFlow(
                console, new UserAdminService(new AccessPolicy(), users, new UnusedPasswordHasher()));
    }

    private static final class UnusedPasswordHasher implements PasswordHasher {

        @Override
        public String hash(char[] password) {
            return "unused-hash";
        }

        @Override
        public boolean matches(char[] password, String encodedHash) {
            return false;
        }
    }

    private User saveUser(String fullName, String username, String email, Role role, boolean active) {
        User saved = users.save(new User(0, fullName, username, email, SENTINEL_HASH, role, true));
        if (!active) {
            users.updateActive(saved.id(), false);
            return saved.withActive(false);
        }
        return saved;
    }
}
