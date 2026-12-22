package com.devconnect.cli;

import com.devconnect.exception.EndOfInputException;

import java.io.Console;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;
import java.util.Scanner;

/**
 * Production console adapter for standard terminal input and output.
 * System streams are never closed because the application does not own them.
 */
public final class StdConsoleIO implements ConsoleIO {

    private static final String END_OF_INPUT_MESSAGE = "No more console input is available.";

    private final Scanner input;
    private final PrintStream output;
    private final Console console;

    public StdConsoleIO() {
        this(System.in, System.out, System.console());
    }

    StdConsoleIO(InputStream inputStream, PrintStream output) {
        this(inputStream, output, null);
    }

    StdConsoleIO(InputStream inputStream, PrintStream output, Console console) {
        this.console = console;
        this.output = Objects.requireNonNull(output);
        // Keep Scanner off System.in when a Console is present so the two readers do not compete.
        this.input = console == null
                ? new Scanner(Objects.requireNonNull(inputStream), StandardCharsets.UTF_8)
                : null;
    }

    @Override
    public void print(String message) {
        output.println(message);
        output.flush();
    }

    @Override
    public void printPrompt(String prompt) {
        output.print(prompt);
        output.flush();
    }

    @Override
    public String readLine() {
        if (console != null) {
            return readInteractiveLine();
        }
        return readPipedLine();
    }

    @Override
    public String readPassword(String prompt) {
        printPrompt(prompt);
        if (console != null) {
            return readHiddenPassword();
        }
        return readPipedLine();
    }

    private String readInteractiveLine() {
        String line = console.readLine();
        if (line == null) {
            throw endOfInput();
        }
        return line;
    }

    private String readPipedLine() {
        if (!input.hasNextLine()) {
            throw endOfInput();
        }
        return input.nextLine();
    }

    private String readHiddenPassword() {
        char[] passwordChars = console.readPassword();
        if (passwordChars == null) {
            throw endOfInput();
        }
        try {
            return new String(passwordChars);
        } finally {
            Arrays.fill(passwordChars, '\0');
        }
    }

    private static EndOfInputException endOfInput() {
        return new EndOfInputException(END_OF_INPUT_MESSAGE);
    }
}
