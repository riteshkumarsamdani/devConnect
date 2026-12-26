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
    static final String EDIT_LABEL = "Edit article";
    static final String VERSION_HISTORY_LABEL = "Version history";
    private static final String BACK_LABEL = "Back";
    private static final String ACTION_MENU_TITLE = "Article actions";

    private final ConsoleIO console;
    private final ArticleService articleService;
    private final ArticleView articleView;
    private final EditArticleFlow editArticleFlow;
    private final VersionHistoryFlow versionHistoryFlow;

    public OpenArticleFlow(
            ConsoleIO console,
            ArticleService articleService,
            ArticleView articleView,
            EditArticleFlow editArticleFlow,
            VersionHistoryFlow versionHistoryFlow) {
        this.console = Objects.requireNonNull(console, "console");
        this.articleService = Objects.requireNonNull(articleService, "articleService");
        this.articleView = Objects.requireNonNull(articleView, "articleView");
        this.editArticleFlow = Objects.requireNonNull(editArticleFlow, "editArticleFlow");
        this.versionHistoryFlow = Objects.requireNonNull(versionHistoryFlow, "versionHistoryFlow");
    }

    public void run(User signedInUser) {
        try {
            int articleId = console.readInt(ARTICLE_ID_PROMPT);
            ArticleDetails details = articleService.getArticleDetails(signedInUser, articleId);
            console.print(articleView.render(details));
            console.print("");
            new ArticleActionMenu(signedInUser, details).show();
        } catch (NotFoundException
                | AuthorizationException
                | ValidationException
                | DataAccessException failure) {
            console.print(failure.getMessage());
            console.print("");
        }
    }

    private final class ArticleActionMenu extends AbstractMenu {

        private final User signedInUser;
        private ArticleDetails currentDetails;

        private ArticleActionMenu(User signedInUser, ArticleDetails currentDetails) {
            super(console);
            this.signedInUser = Objects.requireNonNull(signedInUser, "signedInUser");
            this.currentDetails = Objects.requireNonNull(currentDetails, "currentDetails");
        }

        @Override
        protected String title() {
            return ACTION_MENU_TITLE;
        }

        @Override
        protected List<MenuOption> options() {
            return List.of(
                    new MenuOption(EDIT_LABEL, this::editCurrentArticle),
                    new MenuOption(VERSION_HISTORY_LABEL, this::showVersionHistory),
                    new MenuOption(BACK_LABEL, () -> false));
        }

        private boolean editCurrentArticle() {
            boolean saved = editArticleFlow.run(signedInUser, currentDetails.article());
            if (saved) {
                currentDetails = articleService.getArticleDetails(signedInUser, currentDetails.article().id());
                console.print(articleView.render(currentDetails));
                console.print("");
            }
            return true;
        }

        private boolean showVersionHistory() {
            versionHistoryFlow.run(signedInUser, currentDetails.article());
            return true;
        }
    }
}
