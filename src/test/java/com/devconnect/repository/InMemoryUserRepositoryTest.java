package com.devconnect.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.exception.DuplicateException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.repository.memory.InMemoryUserRepository;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class InMemoryUserRepositoryTest {

    private InMemoryUserRepository users;

    @BeforeEach
    void setUp() {
        users = new InMemoryUserRepository();
    }

    @Test
    void findByUsernameReturnsAliceWhenLookupUsesDifferentCase() {
        users.save(RepositoryFixtures.unsavedAlice());

        User found = users.findByUsername("ALICE").orElseThrow();

        assertEquals("Alice", found.username());
    }

    @Test
    void existsByEmailIgnoresCase() {
        users.save(RepositoryFixtures.unsavedAlice());

        assertTrue(users.existsByEmail("alice@devconnect.local"));
        assertTrue(users.existsByEmail("ALICE@DEVCONNECT.LOCAL"));
        assertFalse(users.existsByEmail("bob@devconnect.local"));
    }

    @Test
    void saveAssignsIncrementingIdsToNewUsers() {
        User first = users.save(RepositoryFixtures.unsavedAlice());
        User second = users.save(RepositoryFixtures.unsavedUser("bob", "bob@devconnect.local"));

        assertEquals(1, first.id());
        assertEquals(2, second.id());
        assertEquals(first, users.findById(1).orElseThrow());
    }

    @Test
    void saveRejectsAUsernameThatDiffersOnlyByCase() {
        users.save(RepositoryFixtures.unsavedAlice());

        DuplicateException exception = assertThrows(
                DuplicateException.class,
                () -> users.save(RepositoryFixtures.unsavedUser("alice", "other@devconnect.local")));

        assertEquals("Username 'alice' is already in use.", exception.getMessage());
    }

    @Test
    void saveRejectsAnEmailThatDiffersOnlyByCase() {
        users.save(RepositoryFixtures.unsavedAlice());

        DuplicateException exception = assertThrows(
                DuplicateException.class,
                () -> users.save(RepositoryFixtures.unsavedUser("bob", "ALICE@DEVCONNECT.LOCAL")));

        assertEquals("Email 'ALICE@DEVCONNECT.LOCAL' is already in use.", exception.getMessage());
    }

    @Test
    void saveKeepsAPositiveIdAndAdvancesLaterGeneratedIds() {
        User saved = users.save(new User(
                7,
                "Alice Example",
                "Alice",
                "Alice@devconnect.local",
                "stored-hash-Alice",
                Role.DEVELOPER,
                true));
        User next = users.save(RepositoryFixtures.unsavedUser("bob", "bob@devconnect.local"));

        assertEquals(7, saved.id());
        assertEquals(8, next.id());
    }

    @Test
    void updateRoleAndActiveKeepTheSameUserIdentity() {
        User saved = users.save(RepositoryFixtures.unsavedAlice());

        users.updateRole(saved.id(), Role.REVIEWER);
        users.updateActive(saved.id(), false);
        User updated = users.findById(saved.id()).orElseThrow();

        assertEquals(saved.id(), updated.id());
        assertEquals(Role.REVIEWER, updated.role());
        assertFalse(updated.active());
        assertEquals("Alice", updated.username());
    }

    @Test
    void displayReadsReturnUsersWithoutAPasswordHash() {
        User saved = users.save(RepositoryFixtures.unsavedAlice());

        User listed = users.findAllForDisplay().getFirst();
        User loaded = users.findDisplayById(saved.id()).orElseThrow();

        assertEquals(saved, listed);
        assertEquals(saved.username(), loaded.username());
        assertThrows(IllegalStateException.class, listed::passwordHash);
        assertThrows(IllegalStateException.class, loaded::passwordHash);
        assertEquals(saved.passwordHash(), users.findById(saved.id()).orElseThrow().passwordHash());
    }

    @Test
    void findAllReturnsAnUnmodifiableSnapshot() {
        users.save(RepositoryFixtures.unsavedAlice());

        List<User> listed = users.findAll();

        assertEquals(1, listed.size());
        assertThrows(UnsupportedOperationException.class, () -> listed.add(RepositoryFixtures.unsavedAlice()));
    }

    @Test
    void updateRoleRejectsAnUnknownUser() {
        assertThrows(NotFoundException.class, () -> users.updateRole(42, Role.REVIEWER));
    }
}
