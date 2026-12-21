package com.devconnect.app;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

class ConsoleAppSmokeTest {

    @Test
    void runPrintsEntryMenuStubAndExitsWhenUserSelectsExit() {
        ByteArrayInputStream input = utf8Input("Exit" + System.lineSeparator());
        ByteArrayOutputStream capturedOutput = new ByteArrayOutputStream();
        PrintStream output = new PrintStream(capturedOutput, true, StandardCharsets.UTF_8);

        new ConsoleApp(input, output).run();

        String printed = capturedOutput.toString(StandardCharsets.UTF_8);
        assertTrue(printed.contains("DevConnect"));
        assertTrue(printed.contains("Entry menu stub"));
        assertTrue(printed.contains("Exit"));
        assertFalse(printed.contains("Unknown option"));
    }

    private static ByteArrayInputStream utf8Input(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }
}
