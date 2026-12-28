package com.devconnect.cli;

import java.util.ArrayList;
import java.util.List;

/**
 * Collects a multi-line snippet. {@code END} on its own line finishes; {@code /cancel} or {@code /back} aborts.
 */
final class MultiLineInput {

    static final String CODE_PROMPT = "Snippet code (type END on a new line to finish, /cancel or /back to abort):";
    static final String CODE_REQUIRED = "Snippet code is required.";
    private static final String END_TOKEN = "END";

    private MultiLineInput() {
    }

    static String readMultiLineCode(ConsoleIO console) {
        while (true) {
            console.print(CODE_PROMPT);
            String codeText = readUntilEnd(console);
            if (!codeText.isBlank()) {
                return codeText;
            }
            console.print(CODE_REQUIRED);
        }
    }

    private static String readUntilEnd(ConsoleIO console) {
        List<String> lines = new ArrayList<>();
        while (true) {
            String line = console.readLine("");
            if (InputCancel.isCancel(line)) {
                throw InputCancel.cancelled();
            }
            if (line.trim().equals(END_TOKEN)) {
                return String.join("\n", lines);
            }
            lines.add(line);
        }
    }
}
