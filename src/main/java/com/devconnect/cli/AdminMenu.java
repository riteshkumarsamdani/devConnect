package com.devconnect.cli;

import com.devconnect.domain.User;
import com.devconnect.service.AuthService;
import java.util.List;
import java.util.Objects;

/**
 * Signed-in menu for administration. Admin accounts do not receive article authoring or review options.
 * Exposes user administration through View all users.
 */
public final class AdminMenu extends AbstractMenu {

    static final String TITLE = "Admin menu";
    static final String VIEW_ALL_USERS_LABEL = "View all users";
    static final String SIGN_OUT_LABEL = "Sign out";

    private final AuthService authService;
    private final User signedInUser;
    private final UserListFlow userListFlow;

    public AdminMenu(ConsoleIO console, AuthService authService, User signedInUser, UserListFlow userListFlow) {
        super(console);
        this.authService = Objects.requireNonNull(authService, "authService");
        this.signedInUser = Objects.requireNonNull(signedInUser, "signedInUser");
        this.userListFlow = Objects.requireNonNull(userListFlow, "userListFlow");
    }

    @Override
    protected String title() {
        return TITLE;
    }

    @Override
    protected List<MenuOption> options() {
        return List.of(
                new MenuOption(VIEW_ALL_USERS_LABEL, this::viewAllUsers),
                new MenuOption(SIGN_OUT_LABEL, this::signOut));
    }

    private boolean viewAllUsers() {
        userListFlow.run(signedInUser);
        return true;
    }

    private boolean signOut() {
        authService.logout();
        return false;
    }
}
