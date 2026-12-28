package com.devconnect.cli;

import com.devconnect.domain.User;
import com.devconnect.dto.AdminArticleItem;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.ArticleService;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Prints every article for an administrator and returns to the caller menu.
 */
public final class AllArticlesFlow {

    static final String HEADING = "All articles";
    static final String EMPTY_MESSAGE = "No articles found";
    static final String TABLE_HEADER = "ID | Title | Technology | Status | Author | Version";
    private static final int MAX_TITLE_WIDTH = 60;
    private static final List<String> TABLE_COLUMNS = List.of(
            "ID", "Title", "Technology", "Status", "Author", "Version");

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
        List<List<String>> rows = new ArrayList<>();
        for (AdminArticleItem item : items) {
            rows.add(tableRow(item));
        }
        for (String line : TableFormatter.format(TABLE_COLUMNS, rows)) {
            console.print(line);
        }
        console.print("");
    }

    private static List<String> tableRow(AdminArticleItem item) {
        return List.of(
                String.valueOf(item.id()),
                TableFormatter.truncate(item.title(), MAX_TITLE_WIDTH),
                item.technology(),
                String.valueOf(item.status()),
                item.authorName(),
                "v" + item.version());
    }
}
