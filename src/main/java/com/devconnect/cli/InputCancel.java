package com.devconnect.cli;

/**
 * Recognizes in-flow abort tokens so ordinary text containing the word "cancel" is still accepted.
 */
public final class InputCancel {

    static final String CANCEL_HINT = "(type /cancel to abort)";
    static final String CANCELLED_MESSAGE = "Cancelled.";
    static final String FLOW_CANCEL_HINT = "Enter /cancel or /back at any prompt to return to the menu.";

    private InputCancel() {
    }

    public static boolean isCancel(String value) {
        if (value == null) {
            return false;
        }
        String trimmed = value.trim();
        return trimmed.equalsIgnoreCase("/cancel") || trimmed.equalsIgnoreCase("/back");
    }

    static void printCancelled(ConsoleIO console) {
        console.print(CANCELLED_MESSAGE);
        console.print("");
    }

    static final class CancelledInputException extends RuntimeException {

        private CancelledInputException() {
            super(CANCELLED_MESSAGE);
        }
    }

    static CancelledInputException cancelled() {
        return new CancelledInputException();
    }
}
