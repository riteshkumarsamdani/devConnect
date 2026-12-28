package com.devconnect.cli;

import com.devconnect.dto.RegistrationRequest;
import com.devconnect.exception.AuthenticationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.DuplicateException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.AuthService;
import com.devconnect.service.DemoDataService;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Entry menu for unauthenticated users.
 */
public final class AuthMenu extends AbstractMenu {

    static final String TITLE = "Entry menu";
    static final String SIGN_IN_LABEL = "Sign in";
    static final String REGISTER_LABEL = "Register";
    static final String LOAD_DEMO_DATA_LABEL = "Load demo data";
    static final String EXIT_LABEL = "Exit";
    static final String REGISTRATION_SUCCESS = "Registration successful.";
    static final String DEMO_ARTICLES_LOADED_MESSAGE = "Sample articles, ratings, and encounters loaded.";
    private static final String FULL_NAME_PROMPT = "Full name: ";
    private static final String USERNAME_PROMPT = "Username: ";
    private static final String EMAIL_PROMPT = "Email: ";
    private static final String PASSWORD_PROMPT = "Password (hidden): ";
    private static final String CONFIRM_PASSWORD_PROMPT = "Confirm password (hidden): ";
    private static final String PASSWORDS_DO_NOT_MATCH = "Passwords do not match";

    private final AuthService authService;
    private final DemoDataService demoDataService;

    public AuthMenu(ConsoleIO console, AuthService authService, DemoDataService demoDataService) {
        super(console);
        this.authService = Objects.requireNonNull(authService, "authService");
        this.demoDataService = Objects.requireNonNull(demoDataService, "demoDataService");
    }

    @Override
    protected String title() {
        return TITLE;
    }

    @Override
    protected List<MenuOption> options() {
        return List.of(
                new MenuOption(SIGN_IN_LABEL, this::signIn),
                new MenuOption(REGISTER_LABEL, this::register),
                new MenuOption(LOAD_DEMO_DATA_LABEL, this::loadDemoData),
                new MenuOption(EXIT_LABEL, this::exit));
    }

    private boolean signIn() {
        String username = console().readLine(USERNAME_PROMPT);
        char[] password = console().readPassword(PASSWORD_PROMPT).toCharArray();
        try {
            authService.login(username, password);
            console().print("");
            return false;
        } catch (ValidationException | AuthenticationException | DataAccessException failure) {
            console().print(failure.getMessage());
            console().print("");
            return true;
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    private boolean register() {
        char[] password = new char[0];
        try {
            String fullName = readAcceptedValue(FULL_NAME_PROMPT, authService::validateFullName);
            String username = readAcceptedValue(USERNAME_PROMPT, authService::validateUsernameForRegistration);
            String email = readAcceptedValue(EMAIL_PROMPT, authService::validateEmailForRegistration);
            password = readConfirmedPassword();
            authService.register(new RegistrationRequest(fullName, username, email, password));
            console().print(REGISTRATION_SUCCESS);
            console().print("");
        } catch (ValidationException | DuplicateException | DataAccessException failure) {
            console().print(failure.getMessage());
            console().print("");
        } finally {
            Arrays.fill(password, '\0');
        }
        return true;
    }

    private String readAcceptedValue(String prompt, Consumer<String> validator) {
        while (true) {
            String value = console().readLine(prompt);
            try {
                validator.accept(value);
                return value;
            } catch (ValidationException | DuplicateException failure) {
                printPromptFailure(failure.getMessage());
            }
        }
    }

    private char[] readConfirmedPassword() {
        while (true) {
            char[] password = console().readPassword(PASSWORD_PROMPT).toCharArray();
            if (!passwordIsAcceptable(password)) {
                Arrays.fill(password, '\0');
                continue;
            }
            char[] confirmation = new char[0];
            boolean matched = false;
            try {
                confirmation = console().readPassword(CONFIRM_PASSWORD_PROMPT).toCharArray();
                matched = Arrays.equals(password, confirmation);
            } finally {
                Arrays.fill(confirmation, '\0');
                if (!matched) {
                    Arrays.fill(password, '\0');
                }
            }
            if (matched) {
                return password;
            }
            printPromptFailure(PASSWORDS_DO_NOT_MATCH);
        }
    }

    private boolean passwordIsAcceptable(char[] password) {
        try {
            authService.validatePassword(password);
            return true;
        } catch (ValidationException invalidPassword) {
            printPromptFailure(invalidPassword.getMessage());
            return false;
        }
    }

    private void printPromptFailure(String message) {
        console().print(message);
        console().print("");
    }

    private boolean loadDemoData() {
        try {
            List<String> loaded = demoDataService.load();
            console().print("Demo users loaded: " + String.join(", ", loaded) + ".");
            console().print(DEMO_ARTICLES_LOADED_MESSAGE);
            console().print("");
        } catch (DuplicateException | DataAccessException failure) {
            console().print(failure.getMessage());
            console().print("");
        }
        return true;
    }

    private boolean exit() {
        return false;
    }
}
