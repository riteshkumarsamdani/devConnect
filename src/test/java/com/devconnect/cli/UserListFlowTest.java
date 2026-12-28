package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.exception.DataAccessException;
import com.devconnect.repository.UserRepository;
import com.devconnect.repository.memory.InMemoryUserRepository;
import com.devconnect.service.AccessPolicy;
import com.devconnect.service.PasswordHasher;
import com.devconnect.service.UserAdminService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UserListFlowTest {

    private static final String SENTINEL_HASH = "secret-hash-value";

    private InMemoryUserRepository users;
    private User admin;
    private User reviewer;
    private User developer;

    @BeforeEach
    void setUp() {
        users = new InMemoryUserRepository();
        admin = saveUser("Ada Admin", "admin", "admin@devconnect.local", Role.ADMIN, true);
        reviewer = saveUser("Rita Reviewer", "rita", "rita@devconnect.local", Role.REVIEWER, true);
        developer = saveUser("Alice Dev", "alice", "alice@devconnect.local", Role.DEVELOPER, true);
    }

    @Test
    void nonEmptyUserListPrintsHeadingHeaderActiveAndDeactivatedRowsWithoutHashes() {
        User bob = saveUser("Bob Dev", "bob", "bob@devconnect.local", Role.DEVELOPER, false);
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        UserListFlow flow = userListFlow(console, users);

        flow.run(admin);

        String printed = console.capturedOutput();
        List<String> table = TableFormatter.format(
                List.of("ID", "Full name", "Username", "Email", "Role", "Status"),
                List.of(
                        row(admin, "Active"),
                        row(reviewer, "Active"),
                        row(developer, "Active"),
                        row(bob, "Deactivated")));
        assertTrue(printed.contains(UserListFlow.HEADING));
        assertTrue(printed.contains(table.get(0)));
        assertTrue(printed.contains(table.get(1)));
        assertTrue(printed.contains(table.get(2)));
        assertTrue(printed.contains(table.get(3)));
        assertTrue(printed.contains(table.get(4)));
        assertFalse(printed.contains(SENTINEL_HASH));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void emptyUserListPrintsEmptyMessageWithoutTableHeader() {
        InMemoryUserRepository emptyUsers = new InMemoryUserRepository();
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        UserListFlow flow = userListFlow(console, emptyUsers);

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains(UserListFlow.EMPTY_MESSAGE));
        assertFalse(printed.contains(UserListFlow.HEADING));
        assertFalse(printed.contains(UserListFlow.TABLE_HEADER));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void nonAdminPrintsAdminPermissionMessageWithoutTableOrStackTrace() {
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        UserListFlow flow = userListFlow(console, users);

        flow.run(developer);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Admin permission is required."));
        assertFalse(printed.contains(UserListFlow.HEADING));
        assertFalse(printed.contains(UserListFlow.TABLE_HEADER));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    @Test
    void dataAccessFailurePrintsMessageWithoutStackTrace() {
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        UserListFlow flow = userListFlow(console, new FailingUserRepository());

        flow.run(admin);

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Users could not be loaded."));
        assertFalse(printed.contains(UserListFlow.HEADING));
        assertFalse(printed.contains(UserListFlow.TABLE_HEADER));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
    }

    private User saveUser(String fullName, String username, String email, Role role, boolean active) {
        User saved = users.save(new User(0, fullName, username, email, SENTINEL_HASH, role, true));
        if (!active) {
            users.updateActive(saved.id(), false);
            return saved.withActive(false);
        }
        return saved;
    }

    private static UserListFlow userListFlow(ScriptedConsoleIO console, UserRepository users) {
        return new UserListFlow(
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

    private static List<String> row(User user, String status) {
        return List.of(
                String.valueOf(user.id()),
                user.fullName(),
                user.username(),
                user.email(),
                String.valueOf(user.role()),
                status);
    }

    private static final class FailingUserRepository implements UserRepository {

        @Override
        public User save(User user) {
            throw new DataAccessException("Users could not be loaded.");
        }

        @Override
        public Optional<User> findById(int userId) {
            throw new DataAccessException("Users could not be loaded.");
        }

        @Override
        public Optional<User> findByUsername(String username) {
            throw new DataAccessException("Users could not be loaded.");
        }

        @Override
        public boolean existsByUsername(String username) {
            throw new DataAccessException("Users could not be loaded.");
        }

        @Override
        public boolean existsByEmail(String email) {
            throw new DataAccessException("Users could not be loaded.");
        }

        @Override
        public List<User> findAll() {
            throw new DataAccessException("Users could not be loaded.");
        }

        @Override
        public void updateRole(int userId, Role role) {
            throw new DataAccessException("Users could not be loaded.");
        }

        @Override
        public void updateActive(int userId, boolean active) {
            throw new DataAccessException("Users could not be loaded.");
        }

        @Override
        public void updatePasswordHash(int userId, String passwordHash) {
            throw new DataAccessException("Users could not be loaded.");
        }

        @Override
        public int countActiveAdmins() {
            throw new DataAccessException("Users could not be loaded.");
        }
    }
}
