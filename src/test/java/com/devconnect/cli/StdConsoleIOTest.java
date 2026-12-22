package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.exception.EndOfInputException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

class StdConsoleIOTest {

    @Test
    void readIntRepromptsOnNonNumericPipedInput() {
        ByteArrayOutputStream capturedOutput = new ByteArrayOutputStream();
        StdConsoleIO console = pipedConsole("abc" + System.lineSeparator() + "4" + System.lineSeparator(),
                capturedOutput);

        int value = console.readInt("Count: ");

        assertEquals(4, value);
        assertTrue(capturedOutput.toString(StandardCharsets.UTF_8).contains(ConsoleIO.ENTER_A_NUMBER_MESSAGE));
    }

    @Test
    void readPasswordFallsBackToAVisibleLineWhenNoInteractiveConsoleExists() {
        ByteArrayOutputStream capturedOutput = new ByteArrayOutputStream();
        StdConsoleIO console = pipedConsole("secret-value" + System.lineSeparator(), capturedOutput);

        String password = console.readPassword("Password: ");

        assertEquals("secret-value", password);
        assertTrue(capturedOutput.toString(StandardCharsets.UTF_8).contains("Password: "));
    }

    @Test
    void readLineThrowsWhenPipedInputHasEnded() {
        StdConsoleIO console = pipedConsole("", new ByteArrayOutputStream());

        assertThrows(EndOfInputException.class, console::readLine);
    }

    private static StdConsoleIO pipedConsole(String text, ByteArrayOutputStream capturedOutput) {
        ByteArrayInputStream input = new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
        PrintStream output = new PrintStream(capturedOutput, true, StandardCharsets.UTF_8);
        return new StdConsoleIO(input, output);
    }
}
