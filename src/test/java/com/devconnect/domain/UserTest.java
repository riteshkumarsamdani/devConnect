package com.devconnect.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.exception.ValidationException;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

class UserTest {

    @Test
    void constructorRejectsMissingRequiredFields() {
        assertThrows(
                ValidationException.class,
                () -> new User(1, " ", "alice", "alice@devconnect.local", "hash", Role.DEVELOPER, true));
        assertThrows(
                ValidationException.class,
                () -> new User(1, "Alice", " ", "alice@devconnect.local", "hash", Role.DEVELOPER, true));
        assertThrows(
                ValidationException.class,
                () -> new User(1, "Alice", "alice", " ", "hash", Role.DEVELOPER, true));
        assertThrows(
                ValidationException.class,
                () -> new User(1, "Alice", "alice", "alice@devconnect.local", " ", Role.DEVELOPER, true));
        assertThrows(
                ValidationException.class,
                () -> new User(1, "Alice", "alice", "alice@devconnect.local", "hash", null, true));
    }

    @Test
    void withRoleReturnsANewUserAndLeavesTheOriginalUnchanged() {
        User original = DomainFixtures.developer();

        User updated = original.withRole(Role.REVIEWER);

        assertNotSame(original, updated);
        assertEquals(Role.DEVELOPER, original.role());
        assertEquals(Role.REVIEWER, updated.role());
        assertTrue(updated.isReviewer());
    }

    @Test
    void withActiveReturnsANewUserAndLeavesTheOriginalUnchanged() {
        User original = DomainFixtures.developer();

        User updated = original.withActive(false);

        assertNotSame(original, updated);
        assertTrue(original.active());
        assertFalse(updated.active());
    }

    @Test
    void toStringOmitsThePasswordHash() {
        User user = DomainFixtures.developer();

        String displayed = user.toString();

        assertFalse(displayed.contains(user.passwordHash()));
        assertFalse(displayed.toLowerCase().contains("hash"));
    }

    @Test
    void displayUserRefusesPasswordHash() {
        User display = User.forDisplay(
                7, "Alice Dev", "alice", "alice@devconnect.local", Role.DEVELOPER, false);

        IllegalStateException exception = assertThrows(IllegalStateException.class, display::passwordHash);

        assertEquals("Password hash is not available for a display user.", exception.getMessage());
        assertFalse(display.active());
    }

    @Test
    void displayAndAuthUsersWithTheSameIdAreEqual() {
        User auth = DomainFixtures.user(7, "alice", Role.DEVELOPER);
        User display = User.forDisplay(
                7, "Alice Dev", "alice", "alice@devconnect.local", Role.REVIEWER, true);

        assertEquals(auth, display);
        assertEquals(auth.hashCode(), display.hashCode());
        assertTrue(auth.sameIdentityAs(display));
    }

    @Test
    void displayUserToStringOmitsEmailAndHash() {
        User display = User.forDisplay(
                7, "Alice Dev", "alice", "alice@devconnect.local", Role.DEVELOPER, true);

        String displayed = display.toString();

        assertFalse(displayed.contains("alice@devconnect.local"));
        assertFalse(displayed.toLowerCase().contains("hash"));
        assertFalse(displayed.contains("alice@"));
    }

    @Test
    void toDisplayUserDropsThePasswordHashAndKeepsIdentity() {
        User auth = DomainFixtures.developer();

        User display = auth.toDisplayUser();

        assertEquals(auth, display);
        assertEquals(auth.username(), display.username());
        assertThrows(IllegalStateException.class, display::passwordHash);
        assertEquals(display, display.toDisplayUser());
    }

    @Test
    void displayUserCopiesKeepPasswordHashUnavailable() {
        User display = User.forDisplay(
                7, "Alice Dev", "alice", "alice@devconnect.local", Role.DEVELOPER, true);

        User renamedRole = display.withRole(Role.REVIEWER);
        User deactivated = display.withActive(false);

        assertEquals(Role.REVIEWER, renamedRole.role());
        assertFalse(deactivated.active());
        assertThrows(IllegalStateException.class, renamedRole::passwordHash);
        assertThrows(IllegalStateException.class, deactivated::passwordHash);
    }

    @Test
    void canAuthorAllowsDevelopersAndReviewersAndRefusesAdministrators() {
        assertTrue(DomainFixtures.developer().canAuthor());
        assertTrue(DomainFixtures.reviewer().canAuthor());
        assertFalse(DomainFixtures.admin().canAuthor());
        assertTrue(DomainFixtures.admin().isAdmin());
    }

    @Test
    void persistedUsersWithTheSameIdAreEqualEvenWhenUsernamesDiffer() {
        User original = DomainFixtures.user(7, "alice", Role.DEVELOPER);
        User renamed = DomainFixtures.user(7, "alicia", Role.REVIEWER);

        assertTrue(original.sameIdentityAs(renamed));
        assertEquals(original, renamed);
        assertEquals(original.hashCode(), renamed.hashCode());
    }

    @Test
    void persistedUsersWithDifferentIdsAreNotEqualEvenWhenUsernamesMatch() {
        User first = DomainFixtures.user(7, "alice", Role.DEVELOPER);
        User second = DomainFixtures.user(8, "alice", Role.DEVELOPER);

        assertFalse(first.sameIdentityAs(second));
        assertNotEquals(first, second);
    }

    @Test
    void unsavedUsersWithTheSameUsernameAreEqualIgnoringCase() {
        User lowerCase = DomainFixtures.user(0, "alice", Role.DEVELOPER);
        User mixedCase = DomainFixtures.user(0, "Alice", Role.REVIEWER);

        assertTrue(lowerCase.sameIdentityAs(mixedCase));
        assertEquals(lowerCase, mixedCase);
        assertEquals(lowerCase.hashCode(), mixedCase.hashCode());
    }

    @Test
    void persistedAndUnsavedUsersAreNeverEqualEvenWhenUsernamesMatch() {
        User persisted = DomainFixtures.user(7, "alice", Role.DEVELOPER);
        User unsaved = DomainFixtures.user(0, "alice", Role.DEVELOPER);

        assertFalse(persisted.sameIdentityAs(unsaved));
        assertNotEquals(persisted, unsaved);
    }

    @Test
    void equalUsersAlwaysHaveEqualHashCodesAndCollapseInAHashSet() {
        User persisted = DomainFixtures.user(7, "alice", Role.DEVELOPER);
        User samePersistedId = DomainFixtures.user(7, "alicia", Role.ADMIN);
        User unsaved = DomainFixtures.user(0, "bob", Role.DEVELOPER);
        User sameUnsavedName = DomainFixtures.user(0, "Bob", Role.REVIEWER);
        Set<User> users = new HashSet<>();

        users.add(persisted);
        users.add(samePersistedId);
        users.add(unsaved);
        users.add(sameUnsavedName);

        assertEquals(persisted.hashCode(), samePersistedId.hashCode());
        assertEquals(unsaved.hashCode(), sameUnsavedName.hashCode());
        assertEquals(2, users.size());
        assertTrue(users.contains(persisted));
        assertTrue(users.contains(unsaved));
    }
}
