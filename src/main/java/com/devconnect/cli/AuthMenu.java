package com.devconnect.cli;

import com.devconnect.dto.RegistrationRequest;
import com.devconnect.exception.AuthenticationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.DuplicateException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.AuthService;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Entry menu for unauthenticated users.
 */
public final class AuthMenu extends AbstractMenu {

    static final String TITLE = "Entry menu";
    static final String SIGN_IN_LABEL = "Sign in";
    static final String REGISTER_LABEL = "Register";
    static final String EXIT_LABEL = "Exit";
    static final String REGISTRATION_SUCCESS = "Registration successful.";
    private static final String FULL_NAME_PROMPT = "Full name: ";
    private static final String USERNAME_PROMPT = "Username: ";
    private static final String EMAIL_PROMPT = "Email: ";
    private static final String PASSWORD_PROMPT = "Password: ";

    private final AuthService authService;

    public AuthMenu(ConsoleIO console, AuthService authService) {
        super(console);
        this.authService = Objects.requireNonNull(authService, "authService");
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
        String fullName = console().readLine(FULL_NAME_PROMPT);
        String username = console().readLine(USERNAME_PROMPT);
        String email = console().readLine(EMAIL_PROMPT);
        char[] password = console().readPassword(PASSWORD_PROMPT).toCharArray();
        try {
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

    private boolean exit() {
        return false;
    }
}
