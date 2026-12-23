package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.repository.UserRepository;
import com.devconnect.repository.memory.InMemoryUserRepository;
import com.devconnect.service.AuthService;
import com.devconnect.service.PasswordHasher;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class AuthMenuTest {

    private static final String PASSWORD = "correct-horse";

    @Test
    void showDisplaysTheRegisterOption() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("2");
        AuthMenu menu = new AuthMenu(console, authService());

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(AuthMenu.TITLE));
        assertTrue(printed.contains("1. " + AuthMenu.REGISTER_LABEL));
        assertTrue(printed.contains("2. " + AuthMenu.EXIT_LABEL));
    }

    @Test
    void registerReadsThePasswordThroughReadPasswordAndNeverPrintsIt() {
        PasswordRecordingConsoleIO console = new PasswordRecordingConsoleIO(
                "1", "Ada Lovelace", "ada", "ada@devconnect.local", PASSWORD, "2");
        InMemoryUserRepository users = new InMemoryUserRepository();
        AuthMenu menu = new AuthMenu(console, new AuthService(users, new StubPasswordHasher()));

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(console.passwordWasRead());
        assertTrue(printed.contains(AuthMenu.REGISTRATION_SUCCESS));
        assertFalse(printed.contains(PASSWORD));
        assertEquals("hashed-password-value", users.findByUsername("ada").orElseThrow().passwordHash());
        assertTrue(printed.contains(AuthMenu.TITLE));
        assertEquals(2, countOccurrences(printed, AuthMenu.TITLE));
    }

    @Test
    void successfulRegistrationReturnsToTheEntryMenu() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                "1", "Ada Lovelace", "ada", "ada@devconnect.local", PASSWORD, "2");
        AuthMenu menu = new AuthMenu(console, authService());

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(AuthMenu.REGISTRATION_SUCCESS));
        assertEquals(2, countOccurrences(printed, AuthMenu.TITLE));
        assertFalse(printed.contains(PASSWORD));
    }

    @Test
    void validationFailureKeepsTheApplicationOnTheEntryMenu() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("1", "  ", "ada", "ada@devconnect.local", PASSWORD, "2");
        InMemoryUserRepository users = new InMemoryUserRepository();
        AuthMenu menu = new AuthMenu(console, new AuthService(users, new StubPasswordHasher()));

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Full name is required."));
        assertEquals(2, countOccurrences(printed, AuthMenu.TITLE));
        assertTrue(users.findAll().isEmpty());
        assertFalse(printed.contains(PASSWORD));
    }

    @Test
    void duplicateUsernameKeepsTheApplicationOnTheEntryMenu() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                "1",
                "Ada Lovelace",
                "ada",
                "ada@devconnect.local",
                PASSWORD,
                "1",
                "Ada Clone",
                "ADA",
                "clone@devconnect.local",
                PASSWORD,
                "2");
        AuthMenu menu = new AuthMenu(console, authService());

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Username already taken"));
        assertEquals(3, countOccurrences(printed, AuthMenu.TITLE));
        assertFalse(printed.contains(PASSWORD));
    }

    @Test
    void passwordIsNotPrintedWhenRegistrationFails() {
        ScriptedConsoleIO console = new ScriptedConsoleIO(
                "1", "Ada Lovelace", "ada", "ada@devconnect.local", PASSWORD, "2");
        AuthService failingAuthService =
                new AuthService(new FailingSaveUserRepository(), new StubPasswordHasher());
        AuthMenu menu = new AuthMenu(console, failingAuthService);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("The user could not be saved."));
        assertFalse(printed.contains(PASSWORD));
        assertEquals(2, countOccurrences(printed, AuthMenu.TITLE));
        assertFalse(printed.contains(AuthMenu.REGISTRATION_SUCCESS));
    }

    private static AuthService authService() {
        return new AuthService(new InMemoryUserRepository(), new StubPasswordHasher());
    }

    private static int countOccurrences(String text, String fragment) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(fragment, index)) >= 0) {
            count++;
            index += fragment.length();
        }
        return count;
    }

    private static final class StubPasswordHasher implements PasswordHasher {

        @Override
        public String hash(char[] password) {
            return "hashed-password-value";
        }

        @Override
        public boolean matches(char[] password, String encodedHash) {
            return "hashed-password-value".equals(encodedHash);
        }
    }

    private static final class PasswordRecordingConsoleIO implements ConsoleIO {

        private final ScriptedConsoleIO delegate;
        private boolean passwordWasRead;

        private PasswordRecordingConsoleIO(String... inputs) {
            this.delegate = new ScriptedConsoleIO(inputs);
        }

        @Override
        public void print(String message) {
            delegate.print(message);
        }

        @Override
        public void printPrompt(String prompt) {
            delegate.printPrompt(prompt);
        }

        @Override
        public String readLine() {
            return delegate.readLine();
        }

        @Override
        public String readPassword(String prompt) {
            passwordWasRead = true;
            return delegate.readPassword(prompt);
        }

        private String capturedOutput() {
            return delegate.capturedOutput();
        }

        private boolean passwordWasRead() {
            return passwordWasRead;
        }
    }

    private static final class FailingSaveUserRepository implements UserRepository {

        @Override
        public User save(User user) {
            throw new DataAccessException("The user could not be saved.");
        }

        @Override
        public Optional<User> findById(int userId) {
            return Optional.empty();
        }

        @Override
        public Optional<User> findByUsername(String username) {
            return Optional.empty();
        }

        @Override
        public boolean existsByUsername(String username) {
            return false;
        }

        @Override
        public boolean existsByEmail(String email) {
            return false;
        }

        @Override
        public List<User> findAll() {
            return List.of();
        }

        @Override
        public void updateRole(int userId, Role role) {
            throw new NotFoundException("User " + userId + " was not found.");
        }

        @Override
        public void updateActive(int userId, boolean active) {
            throw new NotFoundException("User " + userId + " was not found.");
        }
    }
}
