package com.devconnect.cli;

import com.devconnect.domain.User;
import com.devconnect.dto.ArticleDetails;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.ArticleService;
import java.util.List;
import java.util.Objects;

/**
 * Opens one article by id, renders it, and returns to the caller menu.
 */
public final class OpenArticleFlow {

    static final String ARTICLE_ID_PROMPT = "Article ID: ";
    private static final String BACK_LABEL = "Back";
    private static final String ACTION_MENU_TITLE = "Article actions";

    private final ConsoleIO console;
    private final ArticleService articleService;
    private final ArticleView articleView;

    public OpenArticleFlow(ConsoleIO console, ArticleService articleService, ArticleView articleView) {
        this.console = Objects.requireNonNull(console, "console");
        this.articleService = Objects.requireNonNull(articleService, "articleService");
        this.articleView = Objects.requireNonNull(articleView, "articleView");
    }

    public void run(User signedInUser) {
        try {
            int articleId = console.readInt(ARTICLE_ID_PROMPT);
            ArticleDetails details = articleService.getArticleDetails(signedInUser, articleId);
            console.print(articleView.render(details));
            console.print("");
            new ArticleActionMenu(console).show();
        } catch (NotFoundException
                | AuthorizationException
                | ValidationException
                | DataAccessException failure) {
            console.print(failure.getMessage());
            console.print("");
        }
    }

    private static final class ArticleActionMenu extends AbstractMenu {

        private ArticleActionMenu(ConsoleIO console) {
            super(console);
        }

        @Override
        protected String title() {
            return ACTION_MENU_TITLE;
        }

        @Override
        protected List<MenuOption> options() {
            return List.of(new MenuOption(BACK_LABEL, () -> false));
        }
    }
}
