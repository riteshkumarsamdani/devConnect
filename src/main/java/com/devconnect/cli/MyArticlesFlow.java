package com.devconnect.cli;

import com.devconnect.domain.User;
import com.devconnect.dto.AuthoredArticleItem;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.ArticleService;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Set;

/**
 * Prints the signed-in author's articles and returns to the caller menu.
 */
public final class MyArticlesFlow {

    static final String HEADING = "My articles";
    static final String EMPTY_MESSAGE = "You have not written any articles yet";
    static final String TABLE_HEADER = "ID | Title | Technology | Status | Version";
    private static final int MAX_TITLE_WIDTH = 60;
    private static final List<String> TABLE_COLUMNS = List.of(
            "ID", "Title", "Technology", "Status", "Version");

    private final ConsoleIO console;
    private final ArticleService articleService;
    private final OpenArticleFlow openArticleFlow;

    public MyArticlesFlow(ConsoleIO console, ArticleService articleService, OpenArticleFlow openArticleFlow) {
        this.console = Objects.requireNonNull(console, "console");
        this.articleService = Objects.requireNonNull(articleService, "articleService");
        this.openArticleFlow = Objects.requireNonNull(openArticleFlow, "openArticleFlow");
    }

    public void run(User signedInUser) {
        try {
            List<AuthoredArticleItem> items = articleService.listByAuthor(signedInUser);
            printArticles(items);
            openSelectedArticle(signedInUser, items);
        } catch (AuthorizationException | ValidationException | DataAccessException failure) {
            console.print(failure.getMessage());
            console.print("");
        }
    }

    private void openSelectedArticle(User signedInUser, List<AuthoredArticleItem> items) {
        if (items.isEmpty()) {
            return;
        }
        OptionalInt selectedId = ListedIdPrompt.read(
                console, ListedIdPrompt.OPEN_ARTICLE_PROMPT, displayedIds(items));
        if (selectedId.isPresent()) {
            openArticleFlow.openById(signedInUser, selectedId.getAsInt());
        }
    }

    private static Set<Integer> displayedIds(List<AuthoredArticleItem> items) {
        Set<Integer> ids = new LinkedHashSet<>();
        for (AuthoredArticleItem item : items) {
            ids.add(item.id());
        }
        return ids;
    }

    private void printArticles(List<AuthoredArticleItem> items) {
        if (items.isEmpty()) {
            console.print(EMPTY_MESSAGE);
            console.print("");
            return;
        }
        console.print(HEADING);
        List<List<String>> rows = new ArrayList<>();
        for (AuthoredArticleItem item : items) {
            rows.add(tableRow(item));
        }
        for (String line : TableFormatter.format(TABLE_COLUMNS, rows)) {
            console.print(line);
        }
        console.print("");
    }

    private static List<String> tableRow(AuthoredArticleItem item) {
        return List.of(
                String.valueOf(item.id()),
                TableFormatter.truncate(item.title(), MAX_TITLE_WIDTH),
                item.technology(),
                String.valueOf(item.status()),
                "v" + item.version());
    }
}
