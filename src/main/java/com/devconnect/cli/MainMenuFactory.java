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
    private final AuthoringFlows authoringFlows;
    private final ReviewerFlows reviewerFlows;
    private final AdminFlows adminFlows;
    private final ChangePasswordFlow changePasswordFlow;

    public MainMenuFactory(
            ConsoleIO console,
            AuthService authService,
            AuthoringFlows authoringFlows,
            ReviewerFlows reviewerFlows,
            AdminFlows adminFlows,
            ChangePasswordFlow changePasswordFlow) {
        this.console = Objects.requireNonNull(console, "console");
        this.authService = Objects.requireNonNull(authService, "authService");
        this.authoringFlows = Objects.requireNonNull(authoringFlows, "authoringFlows");
        this.reviewerFlows = Objects.requireNonNull(reviewerFlows, "reviewerFlows");
        this.adminFlows = Objects.requireNonNull(adminFlows, "adminFlows");
        this.changePasswordFlow = Objects.requireNonNull(changePasswordFlow, "changePasswordFlow");
    }

    public Menu forUser(User user) {
        User signedInUser = requireUser(user);
        return switch (signedInUser.role()) {
            case DEVELOPER -> new DeveloperMenu(
                    console, authService, signedInUser, authoringFlows, changePasswordFlow);
            case REVIEWER -> new ReviewerMenu(
                    console, authService, signedInUser, authoringFlows, reviewerFlows, changePasswordFlow);
            case ADMIN -> new AdminMenu(console, authService, signedInUser, adminFlows);
        };
    }

    private static User requireUser(User user) {
        if (user == null) {
            throw new ValidationException(USER_REQUIRED);
        }
        return user;
    }
}
