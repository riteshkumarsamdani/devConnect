package com.devconnect.app;

import com.devconnect.cli.AuthMenu;
import com.devconnect.cli.ConsoleIO;
import com.devconnect.cli.SignedInMenu;
import com.devconnect.cli.StdConsoleIO;
import com.devconnect.domain.User;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.EndOfInputException;
import com.devconnect.exception.ValidationException;
import com.devconnect.infra.ConnectionProvider;
import com.devconnect.infra.DatabaseInitializer;
import com.devconnect.repository.sqlite.SqliteUserRepository;
import com.devconnect.service.AuthService;
import com.devconnect.service.Pbkdf2PasswordHasher;
import com.devconnect.service.SessionContext;
import java.util.Objects;

public final class ConsoleApp {
    private static final String APPLICATION_TITLE = "DevConnect";
    private static final String APPLICATION_SUBTITLE =
            "Internal Engineering Knowledge & Troubleshooting Platform";

    private final ConsoleIO console;
    private final AuthService authService;
    private final SessionContext session;

    ConsoleApp(ConsoleIO console, AuthService authService, SessionContext session) {
        this.console = Objects.requireNonNull(console, "console");
        this.authService = Objects.requireNonNull(authService, "authService");
        this.session = Objects.requireNonNull(session, "session");
    }

    public static void main(String[] args) {
        try (ConnectionProvider connectionProvider = new ConnectionProvider()) {
            new DatabaseInitializer(connectionProvider).initialize();
            SessionContext session = new SessionContext();
            AuthService authService = new AuthService(
                    new SqliteUserRepository(connectionProvider), new Pbkdf2PasswordHasher(), session);
            new ConsoleApp(new StdConsoleIO(), authService, session).run();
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
            showMenusUntilExit();
            printGoodbye();
        } catch (EndOfInputException endOfInput) {
            printGoodbye();
        }
    }

    private void showMenusUntilExit() {
        while (true) {
            if (session.isSignedIn()) {
                showSignedInMenu();
            } else {
                new AuthMenu(console, authService).show();
                if (!session.isSignedIn()) {
                    return;
                }
            }
        }
    }

    private void showSignedInMenu() {
        User signedInUser = session.getCurrentUser()
                .orElseThrow(() -> new ValidationException("A signed-in user is required."));
        new SignedInMenu(console, authService, signedInUser).show();
    }

    private void printGoodbye() {
        console.print("Goodbye.");
    }
}
