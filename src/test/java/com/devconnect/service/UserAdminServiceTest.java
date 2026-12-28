package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.dto.UserSummary;
import com.devconnect.exception.AuthenticationException;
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

    private static final String LOGIN_PASSWORD = "correct-horse";
    private static final String LOGIN_HASH = "hashed-password-value";

    private InMemoryUserRepository users;
    private UserAdminService userAdminService;

    @BeforeEach
    void setUp() {
        users = new InMemoryUserRepository();
        userAdminService = new UserAdminService(new AccessPolicy(), users, new StubPasswordHasher());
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
    void adminReadsDoNotLoadPasswordHashes() {
        User admin = saveUser("Ada Admin", "admin", "admin@devconnect.local", Role.ADMIN, true);
        User bob = saveUser("Bob Dev", "bob", "bob@devconnect.local", Role.DEVELOPER, true);

        userAdminService.listUsers(admin);
        User listed = users.findAllForDisplay().getFirst();
        User loaded = users.findDisplayById(bob.id()).orElseThrow();

        assertThrows(IllegalStateException.class, listed::passwordHash);
        assertThrows(IllegalStateException.class, loaded::passwordHash);
        assertFalse(users.findById(bob.id()).orElseThrow().passwordHash().isBlank());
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
        UserAdminService service = new UserAdminService(new AccessPolicy(), rejectingUsers, new StubPasswordHasher());
        User developer = actor(2, "alice", Role.DEVELOPER);

        AuthorizationException exception =
                assertThrows(AuthorizationException.class, () -> service.listUsers(developer));

        assertEquals("Admin permission is required.", exception.getMessage());
        assertEquals(0, rejectingUsers.findAllCalls());
    }

    @Test
    void reviewerCannotListUsersBeforeAnyRepositoryLookup() {
        RejectingUserRepository rejectingUsers = new RejectingUserRepository();
        UserAdminService service = new UserAdminService(new AccessPolicy(), rejectingUsers, new StubPasswordHasher());
        User reviewer = actor(3, "rita", Role.REVIEWER);

        AuthorizationException exception =
                assertThrows(AuthorizationException.class, () -> service.listUsers(reviewer));

        assertEquals("Admin permission is required.", exception.getMessage());
        assertEquals(0, rejectingUsers.findAllCalls());
    }

    @Test
    void nullActorCannotListUsersBeforeAnyRepositoryLookup() {
        RejectingUserRepository rejectingUsers = new RejectingUserRepository();
        UserAdminService service = new UserAdminService(new AccessPolicy(), rejectingUsers, new StubPasswordHasher());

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
        UserAdminService service = new UserAdminService(new AccessPolicy(), rejectingUsers, new StubPasswordHasher());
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
        UserAdminService service = new UserAdminService(new AccessPolicy(), rejectingUsers, new StubPasswordHasher());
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
        UserAdminService service = new UserAdminService(new AccessPolicy(), rejectingUsers, new StubPasswordHasher());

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
    void deactivatedAdminCannotDemoteTheLastActiveAdmin() {
        User ann = saveUser("Ann Admin", "ann", "ann@devconnect.local", Role.ADMIN, true);
        User dan = saveUser("Dan Admin", "dan", "dan@devconnect.local", Role.ADMIN, false);

        AuthorizationException toDeveloper = assertThrows(
                AuthorizationException.class, () -> userAdminService.changeRole(dan, ann.id(), Role.DEVELOPER));
        AuthorizationException toReviewer = assertThrows(
                AuthorizationException.class, () -> userAdminService.changeRole(dan, ann.id(), Role.REVIEWER));

        assertEquals(AccessPolicy.ACCOUNT_INACTIVE, toDeveloper.getMessage());
        assertEquals(AccessPolicy.ACCOUNT_INACTIVE, toReviewer.getMessage());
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

    @Test
    void adminDeactivatesActiveDeveloper() {
        User admin = saveUser("Ada Admin", "admin", "admin@devconnect.local", Role.ADMIN, true);
        User bob = saveUser("Bob Dev", "bob", "bob@devconnect.local", Role.DEVELOPER, true);

        UserSummary updated = userAdminService.setActive(admin, bob.id(), false);

        assertFalse(updated.active());
        assertFalse(users.findById(bob.id()).orElseThrow().active());
    }

    @Test
    void adminReactivatesDeactivatedDeveloper() {
        User admin = saveUser("Ada Admin", "admin", "admin@devconnect.local", Role.ADMIN, true);
        User bob = saveUser("Bob Dev", "bob", "bob@devconnect.local", Role.DEVELOPER, false);

        UserSummary updated = userAdminService.setActive(admin, bob.id(), true);

        assertTrue(updated.active());
        assertTrue(users.findById(bob.id()).orElseThrow().active());
    }

    @Test
    void setActiveThrowsNotFoundForUnknownUserId() {
        User admin = saveUser("Ada Admin", "admin", "admin@devconnect.local", Role.ADMIN, true);

        NotFoundException exception =
                assertThrows(NotFoundException.class, () -> userAdminService.setActive(admin, 99, false));

        assertEquals("User 99 was not found.", exception.getMessage());
    }

    @Test
    void developerCannotSetActiveBeforeAnyRepositoryCall() {
        RejectingUserRepository rejectingUsers = new RejectingUserRepository();
        UserAdminService service = new UserAdminService(new AccessPolicy(), rejectingUsers, new StubPasswordHasher());
        User developer = actor(2, "alice", Role.DEVELOPER);

        AuthorizationException exception =
                assertThrows(AuthorizationException.class, () -> service.setActive(developer, 4, false));

        assertEquals("Admin permission is required.", exception.getMessage());
        assertEquals(0, rejectingUsers.findByIdCalls());
        assertEquals(0, rejectingUsers.updateActiveCalls());
        assertEquals(0, rejectingUsers.countActiveAdminsCalls());
    }

    @Test
    void reviewerCannotSetActiveBeforeAnyRepositoryCall() {
        RejectingUserRepository rejectingUsers = new RejectingUserRepository();
        UserAdminService service = new UserAdminService(new AccessPolicy(), rejectingUsers, new StubPasswordHasher());
        User reviewer = actor(3, "rita", Role.REVIEWER);

        AuthorizationException exception =
                assertThrows(AuthorizationException.class, () -> service.setActive(reviewer, 4, false));

        assertEquals("Admin permission is required.", exception.getMessage());
        assertEquals(0, rejectingUsers.findByIdCalls());
        assertEquals(0, rejectingUsers.updateActiveCalls());
        assertEquals(0, rejectingUsers.countActiveAdminsCalls());
    }

    @Test
    void nullActorCannotSetActiveBeforeAnyRepositoryCall() {
        RejectingUserRepository rejectingUsers = new RejectingUserRepository();
        UserAdminService service = new UserAdminService(new AccessPolicy(), rejectingUsers, new StubPasswordHasher());

        ValidationException exception =
                assertThrows(ValidationException.class, () -> service.setActive(null, 4, false));

        assertEquals("User is required.", exception.getMessage());
        assertEquals(0, rejectingUsers.findByIdCalls());
        assertEquals(0, rejectingUsers.updateActiveCalls());
        assertEquals(0, rejectingUsers.countActiveAdminsCalls());
    }

    @Test
    void adminCannotDeactivateOwnAccount() {
        User admin = saveUser("Ada Admin", "admin", "admin@devconnect.local", Role.ADMIN, true);

        ValidationException exception =
                assertThrows(ValidationException.class, () -> userAdminService.setActive(admin, admin.id(), false));

        assertEquals("You cannot deactivate your own account", exception.getMessage());
        assertTrue(users.findById(admin.id()).orElseThrow().active());
    }

    @Test
    void deactivatedAdminCannotDeactivateTheLastActiveAdmin() {
        User ann = saveUser("Ann Admin", "ann", "ann@devconnect.local", Role.ADMIN, true);
        User dan = saveUser("Dan Admin", "dan", "dan@devconnect.local", Role.ADMIN, false);

        AuthorizationException exception =
                assertThrows(AuthorizationException.class, () -> userAdminService.setActive(dan, ann.id(), false));

        assertEquals(AccessPolicy.ACCOUNT_INACTIVE, exception.getMessage());
        assertTrue(users.findById(ann.id()).orElseThrow().active());
    }

    @Test
    void withTwoActiveAdminsOneCanDeactivateTheOther() {
        User firstAdmin = saveUser("Ada Admin", "admin", "admin@devconnect.local", Role.ADMIN, true);
        User secondAdmin = saveUser("Bea Admin", "bea", "bea@devconnect.local", Role.ADMIN, true);

        UserSummary updated = userAdminService.setActive(firstAdmin, secondAdmin.id(), false);

        assertFalse(updated.active());
        assertFalse(users.findById(secondAdmin.id()).orElseThrow().active());
        assertEquals(1, users.countActiveAdmins());
    }

    @Test
    void deactivatedDeveloperSignInIsRefused() {
        User admin = saveUser("Ada Admin", "admin", "admin@devconnect.local", Role.ADMIN, true);
        User bob = saveLoginDeveloper();
        SessionContext session = new SessionContext();
        AuthService authService = new AuthService(users, new StubPasswordHasher(), session);

        userAdminService.setActive(admin, bob.id(), false);
        AuthenticationException exception = assertThrows(
                AuthenticationException.class, () -> authService.login(bob.username(), LOGIN_PASSWORD.toCharArray()));

        assertEquals("This account is deactivated. Contact an administrator.", exception.getMessage());
        assertFalse(session.isSignedIn());
        assertTrue(session.getCurrentUser().isEmpty());
    }

    @Test
    void adminResetsAnotherUsersPasswordAndReturnsASummaryWithoutTheHash() {
        MappingPasswordHasher hasher = new MappingPasswordHasher();
        UserAdminService mappingAdminService = new UserAdminService(new AccessPolicy(), users, hasher);
        User admin = saveUser("Ada Admin", "admin", "admin@devconnect.local", Role.ADMIN, true);
        User bob = users.save(new User(
                0,
                "Bob Dev",
                "bob",
                "bob@devconnect.local",
                hasher.hash(LOGIN_PASSWORD.toCharArray()),
                Role.DEVELOPER,
                true));
        String newPassword = "reset-horse";

        UserSummary updated = mappingAdminService.resetPassword(admin, bob.id(), newPassword.toCharArray());

        assertEquals(summary(bob), updated);
        assertFalse(updated.toString().contains(LOGIN_PASSWORD));
        assertFalse(updated.toString().contains(newPassword));
        SessionContext session = new SessionContext();
        AuthService authService = new AuthService(users, hasher, session);
        AuthenticationException oldPasswordRejected = assertThrows(
                AuthenticationException.class, () -> authService.login(bob.username(), LOGIN_PASSWORD.toCharArray()));
        assertEquals("Invalid username or password", oldPasswordRejected.getMessage());
        User signedIn = authService.login(bob.username(), newPassword.toCharArray());
        assertEquals(bob.id(), signedIn.id());
    }

    @Test
    void developerCannotResetPasswordBeforeAnyRepositoryCall() {
        RejectingUserRepository rejectingUsers = new RejectingUserRepository();
        UserAdminService service = new UserAdminService(new AccessPolicy(), rejectingUsers, new StubPasswordHasher());
        User developer = actor(2, "alice", Role.DEVELOPER);

        AuthorizationException exception = assertThrows(
                AuthorizationException.class,
                () -> service.resetPassword(developer, 4, LOGIN_PASSWORD.toCharArray()));

        assertEquals("Admin permission is required.", exception.getMessage());
        assertEquals(0, rejectingUsers.findByIdCalls());
    }

    @Test
    void reviewerCannotResetPasswordBeforeAnyRepositoryCall() {
        RejectingUserRepository rejectingUsers = new RejectingUserRepository();
        UserAdminService service = new UserAdminService(new AccessPolicy(), rejectingUsers, new StubPasswordHasher());
        User reviewer = actor(3, "rita", Role.REVIEWER);

        AuthorizationException exception = assertThrows(
                AuthorizationException.class,
                () -> service.resetPassword(reviewer, 4, LOGIN_PASSWORD.toCharArray()));

        assertEquals("Admin permission is required.", exception.getMessage());
        assertEquals(0, rejectingUsers.findByIdCalls());
    }

    @Test
    void nullActorCannotResetPasswordBeforeAnyRepositoryCall() {
        RejectingUserRepository rejectingUsers = new RejectingUserRepository();
        UserAdminService service = new UserAdminService(new AccessPolicy(), rejectingUsers, new StubPasswordHasher());

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> service.resetPassword(null, 4, LOGIN_PASSWORD.toCharArray()));

        assertEquals("User is required.", exception.getMessage());
        assertEquals(0, rejectingUsers.findByIdCalls());
        assertFalse(exception.getMessage().contains(LOGIN_PASSWORD));
    }

    @Test
    void adminCannotResetOwnPassword() {
        User admin = saveUser("Ada Admin", "admin", "admin@devconnect.local", Role.ADMIN, true);
        String originalHash = users.findById(admin.id()).orElseThrow().passwordHash();

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> userAdminService.resetPassword(admin, admin.id(), LOGIN_PASSWORD.toCharArray()));

        assertEquals("Use Change password to update your own password.", exception.getMessage());
        assertEquals(originalHash, users.findById(admin.id()).orElseThrow().passwordHash());
        assertFalse(exception.getMessage().contains(LOGIN_PASSWORD));
    }

    @Test
    void resetPasswordRejectsABlankPassword() {
        User admin = saveUser("Ada Admin", "admin", "admin@devconnect.local", Role.ADMIN, true);
        User bob = saveLoginDeveloper();
        String originalHash = users.findById(bob.id()).orElseThrow().passwordHash();

        ValidationException exception = assertThrows(
                ValidationException.class, () -> userAdminService.resetPassword(admin, bob.id(), "   ".toCharArray()));

        assertEquals("Password is required.", exception.getMessage());
        assertEquals(originalHash, users.findById(bob.id()).orElseThrow().passwordHash());
        assertFalse(exception.getMessage().contains(LOGIN_PASSWORD));
    }

    @Test
    void resetPasswordThrowsNotFoundForUnknownUserId() {
        User admin = saveUser("Ada Admin", "admin", "admin@devconnect.local", Role.ADMIN, true);

        NotFoundException exception = assertThrows(
                NotFoundException.class, () -> userAdminService.resetPassword(admin, 99, LOGIN_PASSWORD.toCharArray()));

        assertEquals("User 99 was not found.", exception.getMessage());
        assertFalse(exception.getMessage().contains(LOGIN_PASSWORD));
    }

    @Test
    void resetPasswordFailuresNeverIncludeThePasswordInTheErrorMessage() {
        User admin = saveUser("Ada Admin", "admin", "admin@devconnect.local", Role.ADMIN, true);

        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> userAdminService.resetPassword(admin, admin.id(), LOGIN_PASSWORD.toCharArray()));

        assertFalse(exception.getMessage().contains(LOGIN_PASSWORD));
        assertFalse(exception.getMessage().contains(LOGIN_HASH));
    }

    @Test
    void reactivatedDeveloperCanSignInAgain() {
        User admin = saveUser("Ada Admin", "admin", "admin@devconnect.local", Role.ADMIN, true);
        User bob = saveLoginDeveloper();
        SessionContext session = new SessionContext();
        AuthService authService = new AuthService(users, new StubPasswordHasher(), session);
        userAdminService.setActive(admin, bob.id(), false);

        userAdminService.setActive(admin, bob.id(), true);
        User signedIn = authService.login(bob.username(), LOGIN_PASSWORD.toCharArray());

        assertEquals(bob.id(), signedIn.id());
        assertTrue(session.isSignedIn());
        assertEquals(bob.id(), session.getCurrentUser().orElseThrow().id());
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

    private User saveLoginDeveloper() {
        return users.save(new User(
                0, "Bob Dev", "bob", "bob@devconnect.local", LOGIN_HASH, Role.DEVELOPER, true));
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
        private int updateActiveCalls;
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

        int updateActiveCalls() {
            return updateActiveCalls;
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
        public Optional<User> findDisplayById(int userId) {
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
        public List<User> findAllForDisplay() {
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
            updateActiveCalls++;
            throw new AssertionError("User repository must not be called.");
        }

        @Override
        public void updatePasswordHash(int userId, String passwordHash) {
            throw new AssertionError("User repository must not be called.");
        }

        @Override
        public int countActiveAdmins() {
            countActiveAdminsCalls++;
            throw new AssertionError("User repository must not be called.");
        }
    }

    private static final class StubPasswordHasher implements PasswordHasher {

        @Override
        public String hash(char[] password) {
            return LOGIN_HASH;
        }

        @Override
        public boolean matches(char[] password, String encodedHash) {
            return password != null
                    && LOGIN_PASSWORD.equals(new String(password))
                    && LOGIN_HASH.equals(encodedHash);
        }
    }
}
