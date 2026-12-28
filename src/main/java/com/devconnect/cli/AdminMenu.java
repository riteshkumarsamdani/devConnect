package com.devconnect.cli;

import com.devconnect.domain.User;
import com.devconnect.service.AuthService;
import java.util.List;
import java.util.Objects;

/**
 * Signed-in menu for administration. Admin accounts do not receive article authoring or review options.
 * Exposes user administration through View all users, Change user role, Activate or deactivate user,
 * and Reset user password, category administration through Manage categories, article listing through
 * View all articles, the knowledge-base summary, and Change password.
 */
public final class AdminMenu extends AbstractMenu {

    static final String TITLE = "Admin menu";
    static final String VIEW_ALL_USERS_LABEL = "View all users";
    static final String CHANGE_ROLE_LABEL = "Change user role";
    static final String ACTIVATION_LABEL = "Activate or deactivate user";
    static final String MANAGE_CATEGORIES_LABEL = "Manage categories";
    static final String ALL_ARTICLES_LABEL = "View all articles";
    static final String SUMMARY_LABEL = "Knowledge-base summary";
    static final String RESET_PASSWORD_LABEL = "Reset user password";
    static final String CHANGE_PASSWORD_LABEL = "Change password";
    static final String SIGN_OUT_LABEL = "Sign out";

    private final AuthService authService;
    private final User signedInUser;
    private final AdminFlows adminFlows;

    public AdminMenu(ConsoleIO console, AuthService authService, User signedInUser, AdminFlows adminFlows) {
        super(console);
        this.authService = Objects.requireNonNull(authService, "authService");
        this.signedInUser = Objects.requireNonNull(signedInUser, "signedInUser");
        this.adminFlows = Objects.requireNonNull(adminFlows, "adminFlows");
    }

    @Override
    protected String title() {
        return TITLE;
    }

    @Override
    protected List<MenuOption> options() {
        return List.of(
                new MenuOption(VIEW_ALL_USERS_LABEL, this::viewAllUsers),
                new MenuOption(CHANGE_ROLE_LABEL, this::changeUserRole),
                new MenuOption(ACTIVATION_LABEL, this::activateOrDeactivateUser),
                new MenuOption(MANAGE_CATEGORIES_LABEL, this::manageCategories),
                new MenuOption(ALL_ARTICLES_LABEL, this::viewAllArticles),
                new MenuOption(SUMMARY_LABEL, this::showSummary),
                new MenuOption(RESET_PASSWORD_LABEL, this::resetUserPassword),
                new MenuOption(CHANGE_PASSWORD_LABEL, this::changePassword),
                new MenuOption(SIGN_OUT_LABEL, this::signOut));
    }

    private boolean viewAllUsers() {
        adminFlows.userList().run(signedInUser);
        return true;
    }

    private boolean changeUserRole() {
        adminFlows.changeRole().run(signedInUser);
        return true;
    }

    private boolean activateOrDeactivateUser() {
        adminFlows.activation().run(signedInUser);
        return true;
    }

    private boolean manageCategories() {
        adminFlows.categories().run(signedInUser);
        return true;
    }

    private boolean viewAllArticles() {
        adminFlows.allArticles().run(signedInUser);
        return true;
    }

    private boolean showSummary() {
        adminFlows.summary().run(signedInUser);
        return true;
    }

    private boolean resetUserPassword() {
        adminFlows.resetPassword().run(signedInUser);
        return true;
    }

    private boolean changePassword() {
        adminFlows.changePassword().run(signedInUser);
        return true;
    }

    private boolean signOut() {
        authService.logout();
        return false;
    }
}
