package com.devconnect.app;

import com.devconnect.cli.AuthMenu;
import com.devconnect.cli.ConsoleIO;
import com.devconnect.cli.StdConsoleIO;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.EndOfInputException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.DatabaseInitializer;
import com.devconnect.repository.sqlite.SqliteUserRepository;
import com.devconnect.service.AuthService;
import com.devconnect.service.Pbkdf2PasswordHasher;
import java.util.Objects;

public final class ConsoleApp {
  private static final String APPLICATION_TITLE = "DevConnect";
  private static final String APPLICATION_SUBTITLE =
      "Internal Engineering Knowledge & Troubleshooting Platform";

  private final ConsoleIO console;
  private final AuthService authService;

  ConsoleApp(ConsoleIO console, AuthService authService) {
    this.console = Objects.requireNonNull(console, "console");
    this.authService = Objects.requireNonNull(authService, "authService");
  }

  public static void main(String[] args) {
    try (ConnectionProvider connectionProvider = new ConnectionProvider()) {
      new DatabaseInitializer(connectionProvider).initialize();
      AuthService authService =
          new AuthService(new SqliteUserRepository(connectionProvider), new Pbkdf2PasswordHasher());
      new ConsoleApp(new StdConsoleIO(), authService).run();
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
      console.print(APPLICATION_TITLE);
      console.print(APPLICATION_SUBTITLE);
      console.print("");
      new AuthMenu(console, authService).show();
      printGoodbye();
    } catch (EndOfInputException endOfInput) {
      printGoodbye();
    }
  }

  private void printGoodbye() {
    console.print("Goodbye.");
  }
}
