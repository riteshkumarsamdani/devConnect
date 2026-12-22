package com.devconnect.app;

import com.devconnect.cli.ConsoleIO;
import com.devconnect.cli.StdConsoleIO;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.EndOfInputException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.DatabaseInitializer;
import java.util.Objects;

public final class ConsoleApp {
  private static final String APPLICATION_TITLE = "DevConnect";
  private static final String EXIT_CHOICE = "Exit";
  private static final String SELECTION_PROMPT = "Select an option: ";

  private final ConsoleIO console;

  ConsoleApp(ConsoleIO console) {
    this.console = Objects.requireNonNull(console, "console");
  }

  public static void main(String[] args) {
    try (ConnectionProvider connectionProvider = new ConnectionProvider()) {
      new DatabaseInitializer(connectionProvider).initialize();
      new ConsoleApp(new StdConsoleIO()).run();
    } catch (DataAccessException exception) {
      reportStartupFailure(exception);
      System.exit(1);
    }
  }

  private static void reportStartupFailure(DataAccessException exception) {
    System.err.println("DevConnect could not start because the database is unavailable.");
    System.err.println(exception.getMessage());
  }

  void run() {
    try {
      boolean running = true;
      while (running) {
        printEntryMenuStub();
        running = shouldContinueAfter(readChoice());
      }
    } catch (EndOfInputException endOfInput) {
      printGoodbye();
    }
  }

  private void printEntryMenuStub() {
    console.print(APPLICATION_TITLE);
    console.print("Internal Engineering Knowledge & Troubleshooting Platform");
    console.print("");
    console.print("Entry menu stub");
    console.print(EXIT_CHOICE);
  }

  private String readChoice() {
    return console.readLine(SELECTION_PROMPT).trim();
  }

  private boolean shouldContinueAfter(String choice) {
    if (EXIT_CHOICE.equals(choice)) {
      printGoodbye();
      return false;
    }
    console.print("Unknown option. Type Exit to leave.");
    console.print("");
    return true;
  }

  private void printGoodbye() { console.print("Goodbye."); }
}
