package com.devconnect.cli;

import com.devconnect.exception.EndOfInputException;

import java.util.Optional;

/**
 * Console boundary used by menus and application services.
 * Implementations hide terminal details such as {@code Scanner} and {@code PrintStream}.
 */
public interface ConsoleIO {

    String ENTER_A_NUMBER_MESSAGE = "Please enter a number.";
    String REQUIRED_VALUE_MESSAGE = "Please enter a value.";

    /**
     * Writes a full line of text.
     */
    void print(String message);

    /**
     * Writes a prompt without a trailing line break.
     */
    void printPrompt(String prompt);

    /**
     * Reads the next line of input.
     *
     * @throws EndOfInputException if no more input is available
     */
    String readLine();

    default String readLine(String prompt) {
        printPrompt(prompt);
        return readLine();
    }

    /**
     * Reads an integer, re-prompting until the input is a valid {@code int}.
     * Blank text, non-numeric text, decimals, and values outside the {@code int} range are rejected.
     */
    default int readInt(String prompt) {
        while (true) {
            Optional<Integer> parsed = parseInteger(readLine(prompt));
            if (parsed.isPresent()) {
                return parsed.get();
            }
            print(ENTER_A_NUMBER_MESSAGE);
        }
    }

    /**
     * Reads a required value, re-prompting while the input is blank.
     */
    default String readRequired(String prompt) {
        while (true) {
            String value = readLine(prompt).trim();
            if (!value.isEmpty()) {
                return value;
            }
            print(REQUIRED_VALUE_MESSAGE);
        }
    }

    /**
     * Reads an optional value. Blank input is accepted and returned as an empty string.
     */
    default String readOptional(String prompt) {
        return readLine(prompt).trim();
    }

    /**
     * Reads a password. Production consoles hide the typed characters when the terminal allows it.
     */
    default String readPassword(String prompt) {
        return readLine(prompt);
    }

    private static Optional<Integer> parseInteger(String rawInput) {
        try {
            return Optional.of(Integer.valueOf(rawInput.trim()));
        } catch (NumberFormatException invalidInteger) {
            return Optional.empty();
        }
    }
}
