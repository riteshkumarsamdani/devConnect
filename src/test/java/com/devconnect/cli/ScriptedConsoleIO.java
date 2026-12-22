package com.devconnect.cli;

import com.devconnect.exception.EndOfInputException;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.Objects;

/**
 * Test double that feeds queued input and captures printed output.
 */
public final class ScriptedConsoleIO implements ConsoleIO {

    private static final String END_OF_INPUT_MESSAGE = "No more scripted input is available.";

    private final Deque<String> inputs;
    private final StringBuilder output = new StringBuilder();

    public ScriptedConsoleIO(String... inputs) {
        this.inputs = new ArrayDeque<>(Arrays.asList(Objects.requireNonNull(inputs)));
    }

    @Override
    public void print(String message) {
        output.append(message).append(System.lineSeparator());
    }

    @Override
    public void printPrompt(String prompt) {
        output.append(prompt);
    }

    @Override
    public String readLine() {
        if (inputs.isEmpty()) {
            throw new EndOfInputException(END_OF_INPUT_MESSAGE);
        }
        return inputs.removeFirst();
    }

    public String capturedOutput() {
        return output.toString();
    }
}
