package com.devconnect.cli;

import com.devconnect.domain.User;
import com.devconnect.service.AuthService;
import java.util.List;
import java.util.Objects;

/**
 * Temporary signed-in menu used until role-specific menus are delivered in E04-S03.
 * The title reflects the authenticated user's role. Sign out is the only action.
 */
public final class SignedInMenu extends AbstractMenu {

    static final String SIGN_OUT_LABEL = "Sign out";
    static final String DEVELOPER_TITLE = "Developer menu";
    static final String REVIEWER_TITLE = "Reviewer menu";
    static final String ADMIN_TITLE = "Admin menu";

    private final AuthService authService;
    private final User signedInUser;

    public SignedInMenu(ConsoleIO console, AuthService authService, User signedInUser) {
        super(console);
        this.authService = Objects.requireNonNull(authService, "authService");
        this.signedInUser = Objects.requireNonNull(signedInUser, "signedInUser");
    }

    @Override
    protected String title() {
        return switch (signedInUser.role()) {
            case DEVELOPER -> DEVELOPER_TITLE;
            case REVIEWER -> REVIEWER_TITLE;
            case ADMIN -> ADMIN_TITLE;
        };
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
