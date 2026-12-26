package com.devconnect.cli;

import com.devconnect.domain.User;
import com.devconnect.dto.AdminArticleItem;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.ArticleService;
import java.util.List;
import java.util.Objects;

/**
 * Prints every article for an administrator and returns to the caller menu.
 */
public final class AllArticlesFlow {

    static final String HEADING = "All articles";
    static final String EMPTY_MESSAGE = "No articles found";
    static final String TABLE_HEADER = "ID | Title | Technology | Status | Author | Version";

    private final ConsoleIO console;
    private final ArticleService articleService;

    public AllArticlesFlow(ConsoleIO console, ArticleService articleService) {
        this.console = Objects.requireNonNull(console, "console");
        this.articleService = Objects.requireNonNull(articleService, "articleService");
    }

    public void run(User signedInUser) {
        try {
            List<AdminArticleItem> items = articleService.listAll(signedInUser);
            printArticles(items);
        } catch (AuthorizationException | ValidationException | DataAccessException failure) {
            console.print(failure.getMessage());
            console.print("");
        }
    }

    private void printArticles(List<AdminArticleItem> items) {
        if (items.isEmpty()) {
            console.print(EMPTY_MESSAGE);
            console.print("");
            return;
        }
        console.print(HEADING);
        console.print(TABLE_HEADER);
        for (AdminArticleItem item : items) {
            console.print(formatRow(item));
        }
        console.print("");
    }

    private static String formatRow(AdminArticleItem item) {
        return item.id()
                + " | "
                + item.title()
                + " | "
                + item.technology()
                + " | "
                + item.status()
                + " | "
                + item.authorName()
                + " | v"
                + item.version();
    }
}
