package com.devconnect.cli;

import com.devconnect.domain.User;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.dto.SearchCriteria;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.SearchService;
import java.util.List;
import java.util.Objects;

/**
 * Collects a search keyword, prints matching article rows, and returns to the caller menu.
 */
public final class SearchFlow {

    static final String KEYWORD_PROMPT = "Keyword: ";
    static final String NO_RESULTS_MESSAGE = "No articles found";
    static final String RESULTS_HEADER = "ID | Title | Technology | Status";

    private final ConsoleIO console;
    private final SearchService searchService;

    public SearchFlow(ConsoleIO console, SearchService searchService) {
        this.console = Objects.requireNonNull(console, "console");
        this.searchService = Objects.requireNonNull(searchService, "searchService");
    }

    public void run(User signedInUser) {
        try {
            String keyword = console.readOptional(KEYWORD_PROMPT);
            List<ArticleSummary> results =
                    searchService.search(signedInUser, new SearchCriteria(keyword, null, null, null));
            printResults(results);
        } catch (ValidationException | AuthorizationException | DataAccessException failure) {
            console.print(failure.getMessage());
            console.print("");
        }
    }

    private void printResults(List<ArticleSummary> results) {
        if (results.isEmpty()) {
            console.print(NO_RESULTS_MESSAGE);
            console.print("");
            return;
        }
        console.print(RESULTS_HEADER);
        for (ArticleSummary result : results) {
            console.print(formatRow(result));
        }
        console.print("");
    }

    private static String formatRow(ArticleSummary result) {
        return result.id()
                + " | "
                + result.title()
                + " | "
                + result.technology()
                + " | "
                + result.status();
    }
}
