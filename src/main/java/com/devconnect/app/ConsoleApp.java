package com.devconnect.app;

import com.devconnect.cli.AuthMenu;
import com.devconnect.cli.ConsoleIO;
import com.devconnect.cli.MainMenuFactory;
import com.devconnect.cli.StdConsoleIO;
import com.devconnect.domain.User;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.EndOfInputException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.AuthService;
import com.devconnect.service.DemoDataService;
import com.devconnect.service.SessionContext;
import java.util.Objects;

public final class ConsoleApp {
    private static final String APPLICATION_TITLE = "DevConnect";
    private static final String APPLICATION_SUBTITLE =
            "Internal Engineering Knowledge & Troubleshooting Platform";

    private final ConsoleIO console;
    private final AuthService authService;
    private final DemoDataService demoDataService;
    private final SessionContext session;
    private final MainMenuFactory mainMenuFactory;

    ConsoleApp(
            ConsoleIO console,
            AuthService authService,
            DemoDataService demoDataService,
            SessionContext session,
            MainMenuFactory mainMenuFactory) {
        this.console = Objects.requireNonNull(console, "console");
        this.authService = Objects.requireNonNull(authService, "authService");
        this.demoDataService = Objects.requireNonNull(demoDataService, "demoDataService");
        this.session = Objects.requireNonNull(session, "session");
        this.mainMenuFactory = Objects.requireNonNull(mainMenuFactory, "mainMenuFactory");
    }

    public static void main(String[] args) {
        try (AppContext context = new AppContext()) {
            context.initialize();
            ConsoleIO console = new StdConsoleIO();
            new ConsoleApp(
                    console,
                    context.authService(),
                    context.demoDataService(),
                    context.session(),
                    context.mainMenuFactory(console))
                    .run();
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
                new AuthMenu(console, authService, demoDataService).show();
                if (!session.isSignedIn()) {
                    return;
                }
            }
        }
    }

    private void showSignedInMenu() {
        User signedInUser = session.getCurrentUser()
                .orElseThrow(() -> new ValidationException("A signed-in user is required."));
        mainMenuFactory.forUser(signedInUser).show();
    }

    private void printGoodbye() {
        console.print("Goodbye.");
    }
}
