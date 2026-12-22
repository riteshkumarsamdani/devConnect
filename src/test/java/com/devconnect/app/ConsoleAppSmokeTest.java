package com.devconnect.app;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.cli.ScriptedConsoleIO;

import org.junit.jupiter.api.Test;

class ConsoleAppSmokeTest {

    @Test
    void runPrintsEntryMenuStubAndExitsWhenUserSelectsExit() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("Exit");

        new ConsoleApp(console).run();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("DevConnect"));
        assertTrue(printed.contains("Entry menu stub"));
        assertTrue(printed.contains("Exit"));
        assertTrue(printed.contains("Goodbye."));
        assertFalse(printed.contains("Unknown option"));
    }

    @Test
    void runRepromptsWhenUserEntersAnUnknownOption() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("Help", "Exit");

        new ConsoleApp(console).run();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Unknown option. Type Exit to leave."));
        assertTrue(printed.contains("Goodbye."));
    }

    @Test
    void runPrintsGoodbyeWhenConsoleInputEnds() {
        ScriptedConsoleIO console = new ScriptedConsoleIO();

        new ConsoleApp(console).run();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("DevConnect"));
        assertTrue(printed.contains("Goodbye."));
        assertFalse(printed.contains("Unknown option"));
    }
}
