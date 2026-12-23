package com.devconnect.app;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.cli.ScriptedConsoleIO;
import com.devconnect.repository.memory.InMemoryUserRepository;
import com.devconnect.service.AuthService;
import com.devconnect.service.PasswordHasher;

import org.junit.jupiter.api.Test;

class ConsoleAppSmokeTest {

    @Test
    void runPrintsTheEntryMenuAndExitsWhenUserSelectsExit() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("2");

        new ConsoleApp(console, authService()).run();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("DevConnect"));
        assertTrue(printed.contains("Entry menu"));
        assertTrue(printed.contains("Register"));
        assertTrue(printed.contains("Exit"));
        assertTrue(printed.contains("Goodbye."));
        assertFalse(printed.contains("Invalid option"));
    }

    @Test
    void runRepromptsWhenUserEntersAnUnknownOption() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("9", "2");

        new ConsoleApp(console, authService()).run();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Invalid option"));
        assertTrue(printed.contains("Goodbye."));
    }

    @Test
    void runPrintsGoodbyeWhenConsoleInputEnds() {
        ScriptedConsoleIO console = new ScriptedConsoleIO();

        new ConsoleApp(console, authService()).run();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("DevConnect"));
        assertTrue(printed.contains("Goodbye."));
        assertFalse(printed.contains("Invalid option"));
    }

    private static AuthService authService() {
        return new AuthService(new InMemoryUserRepository(), new SmokePasswordHasher());
    }

    private static final class SmokePasswordHasher implements PasswordHasher {

        @Override
        public String hash(char[] password) {
            return "hashed-password-value";
        }

        @Override
        public boolean matches(char[] password, String encodedHash) {
            return "hashed-password-value".equals(encodedHash);
        }
    }
}
