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

class ChangeRoleFlowTest {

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
    void promotesDeveloperToReviewerAndPrintsCurrentAndUpdatedRoles() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(String.valueOf(bob.id()), "2");
        ChangeRoleFlow flow = changeRoleFlow(console);

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(ChangeRoleFlow.HEADING));
        assertTrue(printed.contains("ID"));
        assertTrue(printed.contains(bob.username()));
        assertFalse(printed.contains(SENTINEL_HASH));
        assertTrue(printed.contains("User: " + bob.fullName() + " (" + bob.username() + ")"));
        assertTrue(printed.contains("Current role: " + Role.DEVELOPER));
        assertTrue(printed.contains("Role updated: bob is now REVIEWER."));
        assertEquals(Role.REVIEWER, users.findById(bob.id()).orElseThrow().role());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void unknownUserIdPrintsNotFoundWithoutRolePromptOrStackTrace() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("99");
        ChangeRoleFlow flow = changeRoleFlow(console);

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("User 99 was not found."));
        assertFalse(printed.contains(ChangeRoleFlow.ROLE_PROMPT));
        assertFalse(printed.contains("1. DEVELOPER"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void invalidRoleInputRepromptsBeforeUpdating() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(String.valueOf(bob.id()), "abc", "9", "2");
        ChangeRoleFlow flow = changeRoleFlow(console);

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Please enter a number."));
        assertTrue(printed.contains(ChangeRoleFlow.INVALID_OPTION));
        assertTrue(printed.contains("Role updated: bob is now REVIEWER."));
        assertEquals(Role.REVIEWER, users.findById(bob.id()).orElseThrow().role());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void ownRoleChangePrintsRefusalWithoutStackTrace() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(String.valueOf(admin.id()), "2");
        ChangeRoleFlow flow = changeRoleFlow(console);

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("You cannot change your own role"));
        assertEquals(Role.ADMIN, users.findById(admin.id()).orElseThrow().role());
        assertFalse(printed.contains("Role updated:"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void lastActiveAdminDemotionPrintsRefusalWithoutStackTrace() {
        User ann = saveUser("Ann Admin", "ann", "ann@devconnect.local", Role.ADMIN, true);
        User dan = saveUser("Dan Admin", "dan", "dan@devconnect.local", Role.ADMIN, false);
        users.updateRole(admin.id(), Role.DEVELOPER);
        ScriptedConsoleIO console = new ScriptedConsoleIO(String.valueOf(ann.id()), "1");
        ChangeRoleFlow flow = changeRoleFlow(console);

        flow.run(dan);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("The last active administrator cannot be demoted"));
        assertEquals(Role.ADMIN, users.findById(ann.id()).orElseThrow().role());
        assertFalse(printed.contains("Role updated:"));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void blankOrCancelOnUserIdReturnsWithoutChangingRoles() {
        ScriptedConsoleIO blankConsole = new ScriptedConsoleIO("");
        ChangeRoleFlow blankFlow = changeRoleFlow(blankConsole);

        blankFlow.run(admin);

        String blankPrinted = blankConsole.capturedOutput();
        assertTrue(blankPrinted.contains(ChangeRoleFlow.USER_ID_PROMPT));
        assertFalse(blankPrinted.contains("Role updated:"));
        assertEquals(Role.DEVELOPER, users.findById(bob.id()).orElseThrow().role());
        assertFalse(blankPrinted.contains(SENTINEL_HASH));

        ScriptedConsoleIO cancelConsole = new ScriptedConsoleIO("/cancel");
        ChangeRoleFlow cancelFlow = changeRoleFlow(cancelConsole);

        cancelFlow.run(admin);

        String cancelPrinted = cancelConsole.capturedOutput();
        assertTrue(cancelPrinted.contains(InputCancel.CANCELLED_MESSAGE));
        assertFalse(cancelPrinted.contains("Role updated:"));
        assertEquals(Role.DEVELOPER, users.findById(bob.id()).orElseThrow().role());
        assertFalse(cancelPrinted.contains("at com.devconnect"));
    }

    @Test
    void nonAdminPrintsAdminPermissionMessageWithoutRolePromptOrStackTrace() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(String.valueOf(bob.id()), "2");
        ChangeRoleFlow flow = changeRoleFlow(console);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Admin permission is required."));
        assertFalse(printed.contains(ChangeRoleFlow.ROLE_PROMPT));
        assertFalse(printed.contains("1. DEVELOPER"));
        assertEquals(Role.DEVELOPER, users.findById(bob.id()).orElseThrow().role());
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    private ChangeRoleFlow changeRoleFlow(ScriptedConsoleIO console) {
        return new ChangeRoleFlow(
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
