package com.devconnect.cli;

import com.devconnect.exception.ValidationException;
import java.util.Arrays;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Reads hidden password input, converting console strings to {@code char[]} and wiping buffers.
 */
final class PasswordPrompt {

    static final String PASSWORDS_DO_NOT_MATCH = "Passwords do not match.";

    private PasswordPrompt() {
    }

    static char[] readSingle(ConsoleIO console, String prompt, Consumer<char[]> validator) {
        Objects.requireNonNull(console, "console");
        Objects.requireNonNull(validator, "validator");
        while (true) {
            char[] password = readPasswordChars(console, prompt);
            try {
                validator.accept(password);
                char[] accepted = password;
                password = null;
                return accepted;
            } catch (ValidationException invalidPassword) {
                printPromptFailure(console, invalidPassword.getMessage());
            } finally {
                wipe(password);
            }
        }
    }

    static char[] readConfirmed(
            ConsoleIO console, String passwordPrompt, String confirmPrompt, Consumer<char[]> validator) {
        Objects.requireNonNull(console, "console");
        Objects.requireNonNull(validator, "validator");
        while (true) {
            char[] password = new char[0];
            char[] confirmation = new char[0];
            boolean accepted = false;
            try {
                password = readPasswordChars(console, passwordPrompt);
                try {
                    validator.accept(password);
                } catch (ValidationException invalidPassword) {
                    printPromptFailure(console, invalidPassword.getMessage());
                    continue;
                }
                confirmation = readPasswordChars(console, confirmPrompt);
                if (Arrays.equals(password, confirmation)) {
                    accepted = true;
                    return password;
                }
                printPromptFailure(console, PASSWORDS_DO_NOT_MATCH);
            } finally {
                wipe(confirmation);
                if (!accepted) {
                    wipe(password);
                }
            }
        }
    }

    private static char[] readPasswordChars(ConsoleIO console, String prompt) {
        String rawPassword = console.readPassword(prompt);
        if (InputCancel.isCancel(rawPassword)) {
            throw InputCancel.cancelled();
        }
        if (rawPassword == null) {
            return new char[0];
        }
        return rawPassword.toCharArray();
    }

    private static void printPromptFailure(ConsoleIO console, String message) {
        console.print(message);
        console.print("");
    }

    private static void wipe(char[] password) {
        if (password != null) {
            Arrays.fill(password, '\0');
        }
    }
}
