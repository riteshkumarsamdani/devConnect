package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.exception.DuplicateException;
import com.devconnect.repository.memory.ImmediateTransactionManager;
import com.devconnect.repository.memory.InMemoryUserRepository;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DemoDataServiceTest {

    private static final String ENCODED_HASH = "encoded-hash-value";
    private static final String ALREADY_LOADED = "Demo data is already loaded";

    private InMemoryUserRepository users;
    private DemoDataService demoDataService;

    @BeforeEach
    void setUp() {
        users = new InMemoryUserRepository();
        demoDataService = new DemoDataService(users, new StubPasswordHasher(), new ImmediateTransactionManager());
    }

    @Test
    void loadCreatesAllFourDemoUsersWithExpectedRolesAndActiveStatus() {
        List<String> loaded = demoDataService.load();

        assertEquals(List.of("admin", "rita", "alice", "bob"), loaded);
        assertEquals(4, users.findAll().size());
        assertDemoUser("admin", Role.ADMIN);
        assertDemoUser("rita", Role.REVIEWER);
        assertDemoUser("alice", Role.DEVELOPER);
        assertDemoUser("bob", Role.DEVELOPER);
    }

    @Test
    void loadStoresHashedPasswordsAndClearsInputCharArray() {
        RecordingPasswordHasher hasher = new RecordingPasswordHasher();
        demoDataService = new DemoDataService(users, hasher, new ImmediateTransactionManager());

        demoDataService.load();

        assertEquals(4, hasher.capturedPasswords().size());
        for (char[] captured : hasher.capturedPasswords()) {
            for (char character : captured) {
                assertEquals('\0', character);
            }
        }
        for (User user : users.findAll()) {
            assertFalse(user.passwordHash().isBlank());
            assertEquals(ENCODED_HASH, user.passwordHash());
            assertFalse(user.passwordHash().contains("demo-123"));
        }
    }

    @Test
    void repeatedLoadIsRefusedWithAlreadyLoadedMessageAndCreatesNoDuplicates() {
        demoDataService.load();

        DuplicateException refused = assertThrows(DuplicateException.class, demoDataService::load);

        assertEquals(ALREADY_LOADED, refused.getMessage());
        assertEquals(4, users.findAll().size());
    }

    @Test
    void partialPreExistingDemoUsernameRefusesLoadWithoutAddingOthers() {
        users.save(new User(0, "Rita Reviewer", "rita", "rita@devconnect.local", ENCODED_HASH, Role.REVIEWER, true));

        DuplicateException refused = assertThrows(DuplicateException.class, demoDataService::load);

        assertEquals(ALREADY_LOADED, refused.getMessage());
        assertEquals(1, users.findAll().size());
        assertTrue(users.existsByUsername("rita"));
        assertFalse(users.existsByUsername("admin"));
        assertFalse(users.existsByUsername("alice"));
        assertFalse(users.existsByUsername("bob"));
    }

    @Test
    void unrelatedExistingUserDoesNotBlockDemoSeed() {
        users.save(new User(0, "Cara Dev", "cara", "cara@devconnect.local", ENCODED_HASH, Role.DEVELOPER, true));

        List<String> loaded = demoDataService.load();

        assertEquals(List.of("admin", "rita", "alice", "bob"), loaded);
        assertEquals(5, users.findAll().size());
        assertTrue(users.existsByUsername("cara"));
    }

    private void assertDemoUser(String username, Role role) {
        User user = users.findByUsername(username).orElseThrow();
        assertEquals(role, user.role());
        assertTrue(user.active());
    }

    private static final class StubPasswordHasher implements PasswordHasher {

        @Override
        public String hash(char[] password) {
            return ENCODED_HASH;
        }

        @Override
        public boolean matches(char[] password, String encodedHash) {
            return ENCODED_HASH.equals(encodedHash);
        }
    }

    private static final class RecordingPasswordHasher implements PasswordHasher {

        private final List<char[]> capturedPasswords = new ArrayList<>();

        @Override
        public String hash(char[] password) {
            capturedPasswords.add(password);
            return ENCODED_HASH;
        }

        @Override
        public boolean matches(char[] password, String encodedHash) {
            return ENCODED_HASH.equals(encodedHash);
        }

        private List<char[]> capturedPasswords() {
            return capturedPasswords;
        }
    }
}
