package com.devconnect.cli;

import com.devconnect.domain.User;
import com.devconnect.service.AuthService;
import java.util.List;
import java.util.Objects;

/**
 * Signed-in menu for administration. Admin accounts do not receive article authoring or review options.
 * User and category administration options appear here only after those stories are delivered.
 */
public final class AdminMenu extends AbstractMenu {

    static final String TITLE = "Admin menu";
    static final String SIGN_OUT_LABEL = "Sign out";

    private final AuthService authService;

    public AdminMenu(ConsoleIO console, AuthService authService, User signedInUser) {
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
        return List.of(new MenuOption(SIGN_OUT_LABEL, this::signOut));
    }

    private boolean signOut() {
        authService.logout();
        return false;
    }
}
