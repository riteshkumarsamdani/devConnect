package com.devconnect.cli;

import com.devconnect.domain.User;
import com.devconnect.dto.AuthoredArticleItem;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.ArticleService;
import java.util.List;
import java.util.Objects;

/**
 * Prints the signed-in author's articles and returns to the caller menu.
 */
public final class MyArticlesFlow {

    static final String HEADING = "My articles";
    static final String EMPTY_MESSAGE = "You have not written any articles yet";
    static final String TABLE_HEADER = "ID | Title | Technology | Status | Version";

    private final ConsoleIO console;
    private final ArticleService articleService;

    public MyArticlesFlow(ConsoleIO console, ArticleService articleService) {
        this.console = Objects.requireNonNull(console, "console");
        this.articleService = Objects.requireNonNull(articleService, "articleService");
    }

    public void run(User signedInUser) {
        try {
            List<AuthoredArticleItem> items = articleService.listByAuthor(signedInUser);
            printArticles(items);
        } catch (AuthorizationException | ValidationException | DataAccessException failure) {
            console.print(failure.getMessage());
            console.print("");
        }
    }

    private void printArticles(List<AuthoredArticleItem> items) {
        if (items.isEmpty()) {
            console.print(EMPTY_MESSAGE);
            console.print("");
            return;
        }
        console.print(HEADING);
        console.print(TABLE_HEADER);
        for (AuthoredArticleItem item : items) {
            console.print(formatRow(item));
        }
        console.print("");
    }

    private static String formatRow(AuthoredArticleItem item) {
        return item.id()
                + " | "
                + item.title()
                + " | "
                + item.technology()
                + " | "
                + item.status()
                + " | v"
                + item.version();
    }
}
