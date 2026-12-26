package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.exception.DevConnectException;
import com.devconnect.exception.EndOfInputException;
import com.devconnect.exception.ValidationException;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

class AbstractMenuTest {

    @Test
    void showRejectsOutOfRangeSelectionAndDisplaysTheMenuAgain() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("9", "2");
        SampleMenu menu = new SampleMenu(console);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(AbstractMenu.INVALID_OPTION_MESSAGE));
        assertEquals(2, countOccurrences(printed, "Sample menu"));
        assertFalse(menu.searchOpened);
    }

    @Test
    void showDispatchesValidSelectionToTheMatchingAction() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("1", "2");
        SampleMenu menu = new SampleMenu(console);

        menu.show();

        assertTrue(menu.searchOpened);
        assertFalse(console.capturedOutput().contains(AbstractMenu.INVALID_OPTION_MESSAGE));
    }

    @Test
    void showReturnsWhenTerminationOptionIsSelected() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("2");
        SampleMenu menu = new SampleMenu(console);

        menu.show();

        assertFalse(menu.searchOpened);
        assertTrue(console.capturedOutput().contains("2. Back"));
    }

    @Test
    void devConnectExceptionInActionPrintsMessageAndContinuesMenu() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("1", "1");
        FailingThenExitMenu menu = new FailingThenExitMenu(
                console, () -> {
                    throw new ValidationException("Custom error.");
                });

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains("Custom error."));
        assertFalse(printed.contains("Exception"));
        assertFalse(printed.contains("at com.devconnect"));
        assertEquals(2, countOccurrences(printed, "Failing menu"));
    }

    @Test
    void blankDevConnectExceptionMessagePrintsFallbackAndContinuesMenu() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("1", "2");
        FailingThenExitMenu menu = new FailingThenExitMenu(
                console, () -> {
                    throw new BlankMessageException();
                });

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(AbstractMenu.FALLBACK_ERROR_MESSAGE));
        assertFalse(printed.contains("at com.devconnect"));
        assertEquals(2, countOccurrences(printed, "Failing menu"));
    }

    @Test
    void endOfInputExceptionInActionIsRethrownAndNotSwallowed() {
        ScriptedConsoleIO console = new ScriptedConsoleIO("1");
        FailingThenExitMenu menu = new FailingThenExitMenu(
                console, () -> {
                    throw new EndOfInputException("No more console input is available.");
                });

        assertThrows(EndOfInputException.class, menu::show);
    }

    @Test
    void endOfInputExceptionAtSelectionPromptPropagates() {
        ScriptedConsoleIO console = new ScriptedConsoleIO();
        SampleMenu menu = new SampleMenu(console);

        assertThrows(EndOfInputException.class, menu::show);
    }

    private static int countOccurrences(String text, String fragment) {
        int count = 0;
        int index = 0;
        while ((index = text.indexOf(fragment, index)) >= 0) {
            count++;
            index += fragment.length();
        }
        return count;
    }

    private static final class SampleMenu extends AbstractMenu {
        private boolean searchOpened;

        private SampleMenu(ConsoleIO console) {
            super(console);
        }

        @Override
        protected String title() {
            return "Sample menu";
        }

        @Override
        protected List<MenuOption> options() {
            return List.of(
                    new MenuOption("Search", this::openSearch),
                    new MenuOption("Back", () -> false)
            );
        }

        private boolean openSearch() {
            searchOpened = true;
            return true;
        }
    }

    private static final class FailingThenExitMenu extends AbstractMenu {
        private final AtomicInteger attempts = new AtomicInteger();
        private final MenuAction firstAttempt;

        private FailingThenExitMenu(ConsoleIO console, MenuAction firstAttempt) {
            super(console);
            this.firstAttempt = firstAttempt;
        }

        @Override
        protected String title() {
            return "Failing menu";
        }

        @Override
        protected List<MenuOption> options() {
            return List.of(
                    new MenuOption("Search", this::runFirstThenExit),
                    new MenuOption("Back", () -> false)
            );
        }

        private boolean runFirstThenExit() {
            if (attempts.getAndIncrement() == 0) {
                return firstAttempt.execute();
            }
            return false;
        }
    }

    private static final class BlankMessageException extends DevConnectException {
        private BlankMessageException() {
            super("placeholder");
        }

        @Override
        public String getMessage() {
            return "";
        }
    }
}
