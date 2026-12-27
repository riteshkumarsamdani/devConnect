package com.devconnect.cli;

import com.devconnect.exception.DevConnectException;
import com.devconnect.exception.EndOfInputException;
import java.util.List;
import java.util.Objects;

/**
 * Reusable menu loop: display options, read a selection, validate it, and dispatch the matching action.
 * Subclasses supply the title and options. Business work stays in the option actions, not in this loop.
 */
public abstract class AbstractMenu implements Menu {

    static final String INVALID_OPTION_MESSAGE = "Invalid option";
    static final String FALLBACK_ERROR_MESSAGE = "The requested action could not be completed.";
    private static final String SELECTION_PROMPT = "Select an option: ";
    private static final String MENU_DIVIDER = "----------------------------------------";

    private final ConsoleIO console;

    protected AbstractMenu(ConsoleIO console) {
        this.console = Objects.requireNonNull(console, "console");
    }

    @Override
    public final void show() {
        boolean showing = true;
        while (showing) {
            List<MenuOption> options = List.copyOf(options());
            display(options);
            showing = dispatch(options, readSelection());
        }
    }

    protected ConsoleIO console() {
        return console;
    }

    protected abstract String title();

    protected abstract List<MenuOption> options();

    private void display(List<MenuOption> options) {
        console.print(MENU_DIVIDER);
        console.print(title());
        for (int index = 0; index < options.size(); index++) {
            console.print((index + 1) + ". " + options.get(index).label());
        }
        console.print("");
    }

    private int readSelection() {
        return console.readInt(SELECTION_PROMPT);
    }

    private boolean dispatch(List<MenuOption> options, int selection) {
        if (!isValidSelection(selection, options.size())) {
            console.print(INVALID_OPTION_MESSAGE);
            console.print("");
            return true;
        }
        try {
            return options.get(selection - 1).action().execute();
        } catch (EndOfInputException endOfInput) {
            throw endOfInput;
        } catch (DevConnectException failure) {
            console.print(displayMessage(failure));
            console.print("");
            return true;
        }
    }

    private static boolean isValidSelection(int selection, int optionCount) {
        return selection >= 1 && selection <= optionCount;
    }

    private static String displayMessage(DevConnectException failure) {
        String message = failure.getMessage();
        return message == null || message.isBlank() ? FALLBACK_ERROR_MESSAGE : message;
    }
}
