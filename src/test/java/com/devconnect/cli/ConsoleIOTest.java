package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.exception.EndOfInputException;

import org.junit.jupiter.api.Test;

class ConsoleIOTest {

    @Test
    void readIntRejectsNonNumericInputAndReprompts() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("abc", "12");

        int value = console.readInt("Count: ");

        assertEquals(12, value);
        assertTrue(console.capturedOutput().contains(ConsoleIO.ENTER_A_NUMBER_MESSAGE));
    }

    @Test
    void readIntRejectsOverflowAndDecimalInputAccordingToIntegerContract() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("2147483648", "3.5", "8");

        int value = console.readInt("Count: ");

        assertEquals(8, value);
        String printed = console.capturedOutput();
        int firstMessage = printed.indexOf(ConsoleIO.ENTER_A_NUMBER_MESSAGE);
        int secondMessage = printed.indexOf(ConsoleIO.ENTER_A_NUMBER_MESSAGE, firstMessage + 1);
        assertTrue(firstMessage >= 0);
        assertTrue(secondMessage > firstMessage);
    }

    @Test
    void readRequiredRejectsBlankInputAndReprompts() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("   ", "Deadlock");

        String value = console.readRequired("Title: ");

        assertEquals("Deadlock", value);
        assertTrue(console.capturedOutput().contains(ConsoleIO.REQUIRED_VALUE_MESSAGE));
    }

    @Test
    void readOptionalAcceptsBlankInput() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("   ");

        String value = console.readOptional("Notes: ");

        assertEquals("", value);
        assertTrue(console.capturedOutput().contains("Notes: "));
    }

    @Test
    void readIntStopsWhenScriptedInputEnds() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("abc");

        assertThrows(EndOfInputException.class, () -> console.readInt("Count: "));
    }
}
