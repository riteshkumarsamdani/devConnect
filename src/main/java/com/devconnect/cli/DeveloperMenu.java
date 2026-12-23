package com.devconnect.cli;

import com.devconnect.domain.User;
import com.devconnect.service.AuthService;
import java.util.List;
import java.util.Objects;

/**
 * Signed-in menu for users who can author articles. Reviewer menus reuse these operations.
 * Article workflows appear here only after those stories are delivered.
 */
public class DeveloperMenu extends AbstractMenu {

    static final String TITLE = "Developer menu";
    static final String SIGN_OUT_LABEL = "Sign out";

    private final AuthService authService;

    public DeveloperMenu(ConsoleIO console, AuthService authService, User signedInUser) {
        super(console);
        this.authService = Objects.requireNonNull(authService, "authService");
        Objects.requireNonNull(signedInUser, "signedInUser");
    }

    @Override
    protected String title() {
        return TITLE;
    }

    @Override
    protected List<MenuOption> options() {
        return List.of(signOutOption());
    }

    protected final MenuOption signOutOption() {
        return new MenuOption(SIGN_OUT_LABEL, this::signOut);
    }

    private boolean signOut() {
        authService.logout();
        return false;
    }
}
