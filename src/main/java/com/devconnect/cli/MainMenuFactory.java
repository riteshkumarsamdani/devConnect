package com.devconnect.cli;

import com.devconnect.domain.User;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.AuthService;
import java.util.Objects;

/**
 * Selects the signed-in menu that matches the authenticated user's role.
 */
public final class MainMenuFactory {

    static final String USER_REQUIRED = "User is required.";

    private final ConsoleIO console;
    private final AuthService authService;
    private final CreateArticleFlow createArticleFlow;

    public MainMenuFactory(ConsoleIO console, AuthService authService, CreateArticleFlow createArticleFlow) {
        this.console = Objects.requireNonNull(console, "console");
        this.authService = Objects.requireNonNull(authService, "authService");
        this.createArticleFlow = Objects.requireNonNull(createArticleFlow, "createArticleFlow");
    }

    public Menu forUser(User user) {
        User signedInUser = requireUser(user);
        return switch (signedInUser.role()) {
            case DEVELOPER -> new DeveloperMenu(console, authService, signedInUser, createArticleFlow);
            case REVIEWER -> new ReviewerMenu(console, authService, signedInUser, createArticleFlow);
            case ADMIN -> new AdminMenu(console, authService, signedInUser);
        };
    }

    private static User requireUser(User user) {
        if (user == null) {
            throw new ValidationException(USER_REQUIRED);
        }
        return user;
    }
}
