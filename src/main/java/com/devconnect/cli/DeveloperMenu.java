package com.devconnect.cli;

import com.devconnect.domain.User;
import com.devconnect.service.AuthService;
import java.util.List;
import java.util.Objects;

/**
 * Signed-in menu for users who can author articles. Reviewer menus reuse these operations.
 */
public class DeveloperMenu extends AbstractMenu {

    static final String TITLE = "Developer menu";
    static final String CREATE_ARTICLE_LABEL = "Create article";
    static final String SIGN_OUT_LABEL = "Sign out";

    private final AuthService authService;
    private final User signedInUser;
    private final CreateArticleFlow createArticleFlow;

    public DeveloperMenu(
            ConsoleIO console,
            AuthService authService,
            User signedInUser,
            CreateArticleFlow createArticleFlow) {
        super(console);
        this.authService = Objects.requireNonNull(authService, "authService");
        this.signedInUser = Objects.requireNonNull(signedInUser, "signedInUser");
        this.createArticleFlow = Objects.requireNonNull(createArticleFlow, "createArticleFlow");
    }

    @Override
    protected String title() {
        return TITLE;
    }

    @Override
    protected List<MenuOption> options() {
        return List.of(createArticleOption(), signOutOption());
    }

    protected final MenuOption signOutOption() {
        return new MenuOption(SIGN_OUT_LABEL, this::signOut);
    }

    private MenuOption createArticleOption() {
        return new MenuOption(CREATE_ARTICLE_LABEL, this::createArticle);
    }

    private boolean createArticle() {
        createArticleFlow.run(signedInUser);
        return true;
    }

    private boolean signOut() {
        authService.logout();
        return false;
    }
}
