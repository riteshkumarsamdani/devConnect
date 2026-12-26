package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.dto.UserSummary;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.UserRepository;
import com.devconnect.repository.memory.InMemoryUserRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UserAdminServiceTest {

    private InMemoryUserRepository users;
    private UserAdminService userAdminService;

    @BeforeEach
    void setUp() {
        users = new InMemoryUserRepository();
        userAdminService = new UserAdminService(new AccessPolicy(), users);
    }

    @Test
    void adminListsAllUsersWithRolesAndActiveStatus() {
        User admin = saveUser("Ada Admin", "admin", "admin@devconnect.local", Role.ADMIN, true);
        User rita = saveUser("Rita Reviewer", "rita", "rita@devconnect.local", Role.REVIEWER, true);
        User alice = saveUser("Alice Dev", "alice", "alice@devconnect.local", Role.DEVELOPER, true);
        User bob = saveUser("Bob Dev", "bob", "bob@devconnect.local", Role.DEVELOPER, false);

        List<UserSummary> listed = userAdminService.listUsers(admin);

        assertEquals(4, listed.size());
        assertEquals(summary(admin), listed.get(0));
        assertEquals(summary(rita), listed.get(1));
        assertEquals(summary(alice), listed.get(2));
        assertEquals(summary(bob), listed.get(3));
    }

    @Test
    void listUsersReturnsEmptyListWhenNoUsersExist() {
        User admin = actor(1, "admin", Role.ADMIN);

        List<UserSummary> listed = userAdminService.listUsers(admin);

        assertTrue(listed.isEmpty());
    }

    @Test
    void developerCannotListUsersBeforeAnyRepositoryLookup() {
        RejectingUserRepository rejectingUsers = new RejectingUserRepository();
        UserAdminService service = new UserAdminService(new AccessPolicy(), rejectingUsers);
        User developer = actor(2, "alice", Role.DEVELOPER);

        AuthorizationException exception =
                assertThrows(AuthorizationException.class, () -> service.listUsers(developer));

        assertEquals("Admin permission is required.", exception.getMessage());
        assertEquals(0, rejectingUsers.findAllCalls());
    }

    @Test
    void reviewerCannotListUsersBeforeAnyRepositoryLookup() {
        RejectingUserRepository rejectingUsers = new RejectingUserRepository();
        UserAdminService service = new UserAdminService(new AccessPolicy(), rejectingUsers);
        User reviewer = actor(3, "rita", Role.REVIEWER);

        AuthorizationException exception =
                assertThrows(AuthorizationException.class, () -> service.listUsers(reviewer));

        assertEquals("Admin permission is required.", exception.getMessage());
        assertEquals(0, rejectingUsers.findAllCalls());
    }

    @Test
    void nullActorCannotListUsersBeforeAnyRepositoryLookup() {
        RejectingUserRepository rejectingUsers = new RejectingUserRepository();
        UserAdminService service = new UserAdminService(new AccessPolicy(), rejectingUsers);

        ValidationException exception =
                assertThrows(ValidationException.class, () -> service.listUsers(null));

        assertEquals("User is required.", exception.getMessage());
        assertEquals(0, rejectingUsers.findAllCalls());
    }

    @Test
    void adminPromotesDeveloperToReviewer() {
        User admin = saveUser("Ada Admin", "admin", "admin@devconnect.local", Role.ADMIN, true);
        User bob = saveUser("Bob Dev", "bob", "bob@devconnect.local", Role.DEVELOPER, true);

        UserSummary updated = userAdminService.changeRole(admin, bob.id(), Role.REVIEWER);

        assertEquals(Role.REVIEWER, updated.role());
        assertEquals(Role.REVIEWER, users.findById(bob.id()).orElseThrow().role());
    }

    @Test
    void adminDemotesReviewerToDeveloper() {
        User admin = saveUser("Ada Admin", "admin", "admin@devconnect.local", Role.ADMIN, true);
        User rita = saveUser("Rita Reviewer", "rita", "rita@devconnect.local", Role.REVIEWER, true);

        UserSummary updated = userAdminService.changeRole(admin, rita.id(), Role.DEVELOPER);

        assertEquals(Role.DEVELOPER, updated.role());
        assertEquals(Role.DEVELOPER, users.findById(rita.id()).orElseThrow().role());
    }

    @Test
    void changeRoleThrowsNotFoundForUnknownUserId() {
        User admin = saveUser("Ada Admin", "admin", "admin@devconnect.local", Role.ADMIN, true);

        NotFoundException exception = assertThrows(
                NotFoundException.class, () -> userAdminService.changeRole(admin, 99, Role.REVIEWER));

        assertEquals("User 99 was not found.", exception.getMessage());
    }

    @Test
    void developerCannotChangeRoleBeforeAnyRepositoryCall() {
        RejectingUserRepository rejectingUsers = new RejectingUserRepository();
        UserAdminService service = new UserAdminService(new AccessPolicy(), rejectingUsers);
        User developer = actor(2, "alice", Role.DEVELOPER);

        AuthorizationException exception = assertThrows(
                AuthorizationException.class, () -> service.changeRole(developer, 4, Role.REVIEWER));

        assertEquals("Admin permission is required.", exception.getMessage());
        assertEquals(0, rejectingUsers.findByIdCalls());
        assertEquals(0, rejectingUsers.updateRoleCalls());
        assertEquals(0, rejectingUsers.countActiveAdminsCalls());
    }

    @Test
    void reviewerCannotChangeRoleBeforeAnyRepositoryCall() {
        RejectingUserRepository rejectingUsers = new RejectingUserRepository();
        UserAdminService service = new UserAdminService(new AccessPolicy(), rejectingUsers);
        User reviewer = actor(3, "rita", Role.REVIEWER);

        AuthorizationException exception = assertThrows(
                AuthorizationException.class, () -> service.changeRole(reviewer, 4, Role.DEVELOPER));

        assertEquals("Admin permission is required.", exception.getMessage());
        assertEquals(0, rejectingUsers.findByIdCalls());
        assertEquals(0, rejectingUsers.updateRoleCalls());
        assertEquals(0, rejectingUsers.countActiveAdminsCalls());
    }

    @Test
    void nullActorCannotChangeRoleBeforeAnyRepositoryCall() {
        RejectingUserRepository rejectingUsers = new RejectingUserRepository();
        UserAdminService service = new UserAdminService(new AccessPolicy(), rejectingUsers);

        ValidationException exception =
                assertThrows(ValidationException.class, () -> service.changeRole(null, 4, Role.REVIEWER));

        assertEquals("User is required.", exception.getMessage());
        assertEquals(0, rejectingUsers.findByIdCalls());
        assertEquals(0, rejectingUsers.updateRoleCalls());
        assertEquals(0, rejectingUsers.countActiveAdminsCalls());
    }

    @Test
    void nullRoleIsRejectedBeforeLookup() {
        User admin = saveUser("Ada Admin", "admin", "admin@devconnect.local", Role.ADMIN, true);
        User bob = saveUser("Bob Dev", "bob", "bob@devconnect.local", Role.DEVELOPER, true);

        ValidationException exception =
                assertThrows(ValidationException.class, () -> userAdminService.changeRole(admin, bob.id(), null));

        assertEquals("Role is required.", exception.getMessage());
        assertEquals(Role.DEVELOPER, users.findById(bob.id()).orElseThrow().role());
    }

    @Test
    void adminCannotChangeOwnRole() {
        User admin = saveUser("Ada Admin", "admin", "admin@devconnect.local", Role.ADMIN, true);

        ValidationException exception = assertThrows(
                ValidationException.class, () -> userAdminService.changeRole(admin, admin.id(), Role.REVIEWER));

        assertEquals("You cannot change your own role", exception.getMessage());
        assertEquals(Role.ADMIN, users.findById(admin.id()).orElseThrow().role());
    }

    @Test
    void soleActiveAdminCannotBeDemotedToDeveloperOrReviewer() {
        User ann = saveUser("Ann Admin", "ann", "ann@devconnect.local", Role.ADMIN, true);
        User dan = saveUser("Dan Admin", "dan", "dan@devconnect.local", Role.ADMIN, false);

        ValidationException toDeveloper = assertThrows(
                ValidationException.class, () -> userAdminService.changeRole(dan, ann.id(), Role.DEVELOPER));
        ValidationException toReviewer = assertThrows(
                ValidationException.class, () -> userAdminService.changeRole(dan, ann.id(), Role.REVIEWER));

        assertEquals("The last active administrator cannot be demoted", toDeveloper.getMessage());
        assertEquals("The last active administrator cannot be demoted", toReviewer.getMessage());
        assertEquals(Role.ADMIN, users.findById(ann.id()).orElseThrow().role());
    }

    @Test
    void withTwoActiveAdminsOneCanDemoteTheOther() {
        User firstAdmin = saveUser("Ada Admin", "admin", "admin@devconnect.local", Role.ADMIN, true);
        User secondAdmin = saveUser("Bea Admin", "bea", "bea@devconnect.local", Role.ADMIN, true);

        UserSummary updated = userAdminService.changeRole(firstAdmin, secondAdmin.id(), Role.DEVELOPER);

        assertEquals(Role.DEVELOPER, updated.role());
        assertEquals(Role.DEVELOPER, users.findById(secondAdmin.id()).orElseThrow().role());
        assertEquals(1, users.countActiveAdmins());
    }

    @Test
    void deactivatedAdminDoesNotCountAsActiveAndCanBeDemoted() {
        User firstAdmin = saveUser("Ada Admin", "admin", "admin@devconnect.local", Role.ADMIN, true);
        User deactivatedAdmin = saveUser("Dan Admin", "dan", "dan@devconnect.local", Role.ADMIN, false);

        UserSummary updated = userAdminService.changeRole(firstAdmin, deactivatedAdmin.id(), Role.DEVELOPER);

        assertEquals(Role.DEVELOPER, updated.role());
        assertEquals(Role.DEVELOPER, users.findById(deactivatedAdmin.id()).orElseThrow().role());
        assertEquals(1, users.countActiveAdmins());
    }

    private User saveUser(String fullName, String username, String email, Role role, boolean active) {
        User saved = users.save(new User(0, fullName, username, email, "secret-hash-value", role, true));
        if (!active) {
            users.updateActive(saved.id(), false);
            return saved.withActive(false);
        }
        return saved;
    }

    private static UserSummary summary(User user) {
        return new UserSummary(
                user.id(), user.fullName(), user.username(), user.email(), user.role(), user.active());
    }

    private static User actor(int id, String username, Role role) {
        return new User(
                id,
                username + " Example",
                username,
                username + "@devconnect.local",
                "stored-hash",
                role,
                true);
    }

    private static final class RejectingUserRepository implements UserRepository {

        private int findAllCalls;
        private int findByIdCalls;
        private int updateRoleCalls;
        private int countActiveAdminsCalls;

        int findAllCalls() {
            return findAllCalls;
        }

        int findByIdCalls() {
            return findByIdCalls;
        }

        int updateRoleCalls() {
            return updateRoleCalls;
        }

        int countActiveAdminsCalls() {
            return countActiveAdminsCalls;
        }

        @Override
        public User save(User user) {
            throw new AssertionError("User repository must not be called.");
        }

        @Override
        public Optional<User> findById(int userId) {
            findByIdCalls++;
            throw new AssertionError("User repository must not be called.");
        }

        @Override
        public Optional<User> findByUsername(String username) {
            throw new AssertionError("User repository must not be called.");
        }

        @Override
        public boolean existsByUsername(String username) {
            throw new AssertionError("User repository must not be called.");
        }

        @Override
        public boolean existsByEmail(String email) {
            throw new AssertionError("User repository must not be called.");
        }

        @Override
        public List<User> findAll() {
            findAllCalls++;
            throw new AssertionError("findAll must not be called before authorization.");
        }

        @Override
        public void updateRole(int userId, Role role) {
            updateRoleCalls++;
            throw new AssertionError("User repository must not be called.");
        }

        @Override
        public void updateActive(int userId, boolean active) {
            throw new AssertionError("User repository must not be called.");
        }

        @Override
        public int countActiveAdmins() {
            countActiveAdminsCalls++;
            throw new AssertionError("User repository must not be called.");
        }
    }
}
