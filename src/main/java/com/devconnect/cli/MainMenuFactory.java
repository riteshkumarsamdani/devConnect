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
    private final SearchFlow searchFlow;
    private final CreateArticleFlow createArticleFlow;
    private final OpenArticleFlow openArticleFlow;
    private final ReviewQueueFlow reviewQueueFlow;
    private final VerifyArticleFlow verifyArticleFlow;
    private final UserListFlow userListFlow;

    public MainMenuFactory(
            ConsoleIO console,
            AuthService authService,
            SearchFlow searchFlow,
            CreateArticleFlow createArticleFlow,
            OpenArticleFlow openArticleFlow,
            ReviewQueueFlow reviewQueueFlow,
            VerifyArticleFlow verifyArticleFlow,
            UserListFlow userListFlow) {
        this.console = Objects.requireNonNull(console, "console");
        this.authService = Objects.requireNonNull(authService, "authService");
        this.searchFlow = Objects.requireNonNull(searchFlow, "searchFlow");
        this.createArticleFlow = Objects.requireNonNull(createArticleFlow, "createArticleFlow");
        this.openArticleFlow = Objects.requireNonNull(openArticleFlow, "openArticleFlow");
        this.reviewQueueFlow = Objects.requireNonNull(reviewQueueFlow, "reviewQueueFlow");
        this.verifyArticleFlow = Objects.requireNonNull(verifyArticleFlow, "verifyArticleFlow");
        this.userListFlow = Objects.requireNonNull(userListFlow, "userListFlow");
    }

    public Menu forUser(User user) {
        User signedInUser = requireUser(user);
        return switch (signedInUser.role()) {
            case DEVELOPER -> new DeveloperMenu(
                    console, authService, signedInUser, searchFlow, createArticleFlow, openArticleFlow);
            case REVIEWER -> new ReviewerMenu(
                    console,
                    authService,
                    signedInUser,
                    searchFlow,
                    createArticleFlow,
                    openArticleFlow,
                    reviewQueueFlow,
                    verifyArticleFlow);
            case ADMIN -> new AdminMenu(console, authService, signedInUser, userListFlow);
        };
    }

    private static User requireUser(User user) {
        if (user == null) {
            throw new ValidationException(USER_REQUIRED);
        }
        return user;
    }
}
