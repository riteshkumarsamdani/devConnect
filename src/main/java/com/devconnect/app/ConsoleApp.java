package com.devconnect.app;

import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

public final class ConsoleApp {
    private static final String APPLICATION_TITLE = "DevConnect";
    private static final String EXIT_CHOICE = "Exit";

    private final Scanner input;
    private final PrintStream output;

    ConsoleApp(InputStream inputStream, PrintStream output) {
        this.input = new Scanner(inputStream, StandardCharsets.UTF_8);
        this.output = output;
    }

    public static void main(String[] args) {
        new ConsoleApp(System.in, System.out).run();
    }

    void run() {
        boolean running = true;
        while (running) {
            printEntryMenuStub();
            running = shouldContinueAfter(readChoice());
        }
    }

    private void printEntryMenuStub() {
        output.println(APPLICATION_TITLE);
        output.println("Internal Engineering Knowledge & Troubleshooting Platform");
        output.println();
        output.println("Entry menu stub");
        output.println(EXIT_CHOICE);
        output.print("Select an option: ");
    }

    private String readChoice() {
        if (!input.hasNextLine()) {
            return EXIT_CHOICE;
        }
        return input.nextLine().trim();
    }

    private boolean shouldContinueAfter(String choice) {
        if (EXIT_CHOICE.equals(choice)) {
            output.println("Goodbye.");
            return false;
        }
        output.println("Unknown option. Type Exit to leave.");
        output.println();
        return true;
    }
}
