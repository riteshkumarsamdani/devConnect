package com.devconnect.cli;

import com.devconnect.dto.UserSummary;
import com.devconnect.exception.NotFoundException;
import java.util.List;
import java.util.Locale;
import java.util.OptionalInt;

/**
 * Shared console prompts for integers, yes/no answers, cancel tokens, and user-id lookup.
 */
final class ConsolePrompts {

    private ConsolePrompts() {
    }

    static OptionalInt parseInteger(String rawChoice) {
        try {
            return OptionalInt.of(Integer.parseInt(rawChoice.trim()));
        } catch (NumberFormatException invalidNumber) {
            return OptionalInt.empty();
        }
    }

    static void abortIfCancelled(String value) {
        if (InputCancel.isCancel(value)) {
            throw InputCancel.cancelled();
        }
    }

    static String readCancellableLine(ConsoleIO console, String prompt) {
        String value = console.readLine(prompt);
        abortIfCancelled(value);
        return value;
    }

    static String readCancellableOptional(ConsoleIO console, String prompt) {
        return readCancellableLine(console, prompt).trim();
    }

    static boolean readYesNo(ConsoleIO console, String prompt, String invalidMessage) {
        while (true) {
            String rawAnswer = console.readLine(prompt);
            abortIfCancelled(rawAnswer);
            String answer = rawAnswer.trim().toLowerCase(Locale.ROOT);
            if (answer.equals("y") || answer.equals("yes")) {
                return true;
            }
            if (answer.equals("n") || answer.equals("no") || answer.isEmpty()) {
                return false;
            }
            console.print(invalidMessage);
        }
    }

    static OptionalInt readOptionalUserId(ConsoleIO console, String prompt) {
        while (true) {
            String rawChoice = console.readLine(prompt);
            if (rawChoice == null || rawChoice.isBlank()) {
                return OptionalInt.empty();
            }
            if (InputCancel.isCancel(rawChoice)) {
                InputCancel.printCancelled(console);
                return OptionalInt.empty();
            }
            OptionalInt parsed = parseInteger(rawChoice);
            if (parsed.isEmpty()) {
                console.print(ConsoleIO.ENTER_A_NUMBER_MESSAGE);
                continue;
            }
            return parsed;
        }
    }

    static UserSummary findUserById(List<UserSummary> users, int userId) {
        return users.stream()
                .filter(user -> user.id() == userId)
                .findFirst()
                .orElseThrow(() -> new NotFoundException("User " + userId + " was not found."));
    }
}
