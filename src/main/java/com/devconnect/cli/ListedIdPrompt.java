package com.devconnect.cli;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.ToIntFunction;

/**
 * Reads an identifier from a displayed list. Blank or cancel returns empty so the caller can leave.
 */
final class ListedIdPrompt {

    static final String OPEN_ARTICLE_PROMPT = "Open article ID (blank to go back): ";
    static final String VERIFY_ARTICLE_PROMPT = "Verify article ID (blank to go back): ";
    static final String INVALID_LISTED_ARTICLE = "Select an article ID from the list above.";

    private ListedIdPrompt() {
    }

    static OptionalInt read(ConsoleIO console, String prompt, Set<Integer> allowedIds) {
        while (true) {
            String rawChoice = console.readLine(prompt);
            if (rawChoice == null || rawChoice.isBlank()) {
                return OptionalInt.empty();
            }
            if (InputCancel.isCancel(rawChoice)) {
                InputCancel.printCancelled(console);
                return OptionalInt.empty();
            }
            OptionalInt parsed = ConsolePrompts.parseInteger(rawChoice);
            if (parsed.isEmpty()) {
                console.print(ConsoleIO.ENTER_A_NUMBER_MESSAGE);
                continue;
            }
            int articleId = parsed.getAsInt();
            if (!allowedIds.contains(articleId)) {
                console.print(INVALID_LISTED_ARTICLE);
                continue;
            }
            return OptionalInt.of(articleId);
        }
    }

    static <T> Set<Integer> displayedIds(List<T> items, ToIntFunction<T> id) {
        Set<Integer> ids = new LinkedHashSet<>();
        for (T item : items) {
            ids.add(id.applyAsInt(item));
        }
        return ids;
    }
}
