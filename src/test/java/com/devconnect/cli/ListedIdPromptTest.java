package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.OptionalInt;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ListedIdPromptTest {

    private static final Set<Integer> LISTED_IDS = Set.of(2, 5);

    @Test
    void blankInputReturnsEmptyWithoutAnErrorMessage() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("");

        OptionalInt selected = ListedIdPrompt.read(console, ListedIdPrompt.OPEN_ARTICLE_PROMPT, LISTED_IDS);

        assertTrue(selected.isEmpty());
        String printed = console.capturedOutput();
        assertTrue(printed.contains(ListedIdPrompt.OPEN_ARTICLE_PROMPT));
        assertFalse(printed.contains(ConsoleIO.ENTER_A_NUMBER_MESSAGE));
        assertFalse(printed.contains(ListedIdPrompt.INVALID_LISTED_ARTICLE));
        assertFalse(printed.contains(InputCancel.CANCELLED_MESSAGE));
    }

    @Test
    void cancelTokenPrintsCancelledAndReturnsEmpty() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("/cancel");

        OptionalInt selected = ListedIdPrompt.read(console, ListedIdPrompt.OPEN_ARTICLE_PROMPT, LISTED_IDS);

        assertTrue(selected.isEmpty());
        assertTrue(console.capturedOutput().contains(InputCancel.CANCELLED_MESSAGE));
    }

    @Test
    void backTokenPrintsCancelledAndReturnsEmpty() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("/back");

        OptionalInt selected = ListedIdPrompt.read(console, ListedIdPrompt.VERIFY_ARTICLE_PROMPT, LISTED_IDS);

        assertTrue(selected.isEmpty());
        assertTrue(console.capturedOutput().contains(InputCancel.CANCELLED_MESSAGE));
    }

    @Test
    void nonNumericInputIsRepromptedUntilAListedIdIsEntered() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("abc", "5");

        OptionalInt selected = ListedIdPrompt.read(console, ListedIdPrompt.OPEN_ARTICLE_PROMPT, LISTED_IDS);

        assertEquals(5, selected.orElseThrow());
        assertTrue(console.capturedOutput().contains(ConsoleIO.ENTER_A_NUMBER_MESSAGE));
    }

    @Test
    void unlistedIdIsRepromptedUntilAListedIdIsEntered() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("9", "2");

        OptionalInt selected = ListedIdPrompt.read(console, ListedIdPrompt.OPEN_ARTICLE_PROMPT, LISTED_IDS);

        assertEquals(2, selected.orElseThrow());
        assertTrue(console.capturedOutput().contains(ListedIdPrompt.INVALID_LISTED_ARTICLE));
    }

    @Test
    void listedIdIsReturned() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("2");

        OptionalInt selected = ListedIdPrompt.read(console, ListedIdPrompt.OPEN_ARTICLE_PROMPT, LISTED_IDS);

        assertEquals(2, selected.orElseThrow());
        String printed = console.capturedOutput();
        assertFalse(printed.contains(ConsoleIO.ENTER_A_NUMBER_MESSAGE));
        assertFalse(printed.contains(ListedIdPrompt.INVALID_LISTED_ARTICLE));
    }
}
