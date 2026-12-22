package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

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
}
