package com.devconnect.cli;

import com.devconnect.domain.User;
import com.devconnect.service.AuthService;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Signed-in menu for users who can author articles. Reviewer menus reuse these operations.
 */
public class DeveloperMenu extends AbstractMenu {

    static final String TITLE = "Developer menu";
    static final String SEARCH_ARTICLES_LABEL = "Search articles";
    static final String CREATE_ARTICLE_LABEL = "Create article";
    static final String OPEN_ARTICLE_LABEL = "Open article by id";
    static final String MY_ARTICLES_LABEL = "My articles";
    static final String FREQUENT_PROBLEMS_LABEL = "Frequently encountered problems";
    static final String CHANGE_PASSWORD_LABEL = "Change password";
    static final String SIGN_OUT_LABEL = "Sign out";

    private final AuthService authService;
    private final User signedInUser;
    private final AuthoringFlows authoringFlows;
    private final ChangePasswordFlow changePasswordFlow;

    public DeveloperMenu(
            ConsoleIO console,
            AuthService authService,
            User signedInUser,
            AuthoringFlows authoringFlows,
            ChangePasswordFlow changePasswordFlow) {
        super(console);
        this.authService = Objects.requireNonNull(authService, "authService");
        this.signedInUser = Objects.requireNonNull(signedInUser, "signedInUser");
        this.authoringFlows = Objects.requireNonNull(authoringFlows, "authoringFlows");
        this.changePasswordFlow = Objects.requireNonNull(changePasswordFlow, "changePasswordFlow");
    }

    @Override
    protected String title() {
        return TITLE;
    }

    @Override
    protected List<MenuOption> options() {
        List<MenuOption> options = new ArrayList<>(authoringOptions());
        options.add(changePasswordOption());
        options.add(signOutOption());
        return options;
    }

    protected final List<MenuOption> authoringOptions() {
        return List.of(
                searchArticlesOption(),
                createArticleOption(),
                openArticleOption(),
                myArticlesOption(),
                frequentProblemsOption());
    }

    protected final User signedInUser() {
        return signedInUser;
    }

    private MenuOption searchArticlesOption() {
        return new MenuOption(SEARCH_ARTICLES_LABEL, this::searchArticles);
    }

    private boolean searchArticles() {
        authoringFlows.search().run(signedInUser);
        return true;
    }

    protected final MenuOption changePasswordOption() {
        return new MenuOption(CHANGE_PASSWORD_LABEL, this::changePassword);
    }

    protected final MenuOption signOutOption() {
        return new MenuOption(SIGN_OUT_LABEL, this::signOut);
    }

    private MenuOption createArticleOption() {
        return new MenuOption(CREATE_ARTICLE_LABEL, this::createArticle);
    }

    private boolean createArticle() {
        authoringFlows.createArticle().run(signedInUser);
        return true;
    }

    private MenuOption openArticleOption() {
        return new MenuOption(OPEN_ARTICLE_LABEL, this::openArticle);
    }

    private boolean openArticle() {
        authoringFlows.openArticle().run(signedInUser);
        return true;
    }

    private MenuOption myArticlesOption() {
        return new MenuOption(MY_ARTICLES_LABEL, this::myArticles);
    }

    private boolean myArticles() {
        authoringFlows.myArticles().run(signedInUser);
        return true;
    }

    private MenuOption frequentProblemsOption() {
        return new MenuOption(FREQUENT_PROBLEMS_LABEL, this::frequentProblems);
    }

    private boolean frequentProblems() {
        authoringFlows.frequentProblems().run(signedInUser);
        return true;
    }

    private boolean changePassword() {
        changePasswordFlow.run(signedInUser);
        return true;
    }

    private boolean signOut() {
        authService.logout();
        return false;
    }
}
