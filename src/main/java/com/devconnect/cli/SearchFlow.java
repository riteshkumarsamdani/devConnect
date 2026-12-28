package com.devconnect.cli;

import com.devconnect.domain.Category;
import com.devconnect.domain.User;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.dto.SearchCriteria;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.CategoryService;
import com.devconnect.service.SearchService;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * Collects a search keyword and optional technology, tag, and status filters,
 * prints matching article rows, and returns to the caller menu.
 */
public final class SearchFlow {

    static final String KEYWORD_PROMPT = "Keyword: ";
    static final String NO_RESULTS_MESSAGE = "No articles found";
    static final String RESULTS_HEADER = "ID | Title | Technology | Status | Avg rating | Ratings | Encounters";
    private static final int MAX_TITLE_WIDTH = 60;
    private static final List<String> TABLE_COLUMNS = List.of(
            "ID", "Title", "Technology", "Status", "Avg rating", "Ratings", "Encounters");
    static final String TECHNOLOGY_PROMPT = "Technology (blank for any): ";
    static final String TAG_PROMPT = "Tag (blank for any): ";
    static final String STATUS_PROMPT = "Status (blank for any): ";
    static final String INVALID_NUMBER_MESSAGE = "Please enter a number.";
    static final String INVALID_OPTION_MESSAGE = "Invalid option";
    private static final String ANY_STATUS_OPTION = "1. Any";
    private static final String VERIFIED_STATUS_OPTION = "2. Verified";
    private static final String UNVERIFIED_STATUS_OPTION = "3. Unverified";

    private final ConsoleIO console;
    private final SearchService searchService;
    private final CategoryService categoryService;
    private final OpenArticleFlow openArticleFlow;

    public SearchFlow(
            ConsoleIO console,
            SearchService searchService,
            CategoryService categoryService,
            OpenArticleFlow openArticleFlow) {
        this.console = Objects.requireNonNull(console, "console");
        this.searchService = Objects.requireNonNull(searchService, "searchService");
        this.categoryService = Objects.requireNonNull(categoryService, "categoryService");
        this.openArticleFlow = Objects.requireNonNull(openArticleFlow, "openArticleFlow");
    }

    public void run(User signedInUser) {
        try {
            String keyword = console.readOptional(KEYWORD_PROMPT);
            Optional<Integer> categoryId = readCategoryId(signedInUser);
            String tag = console.readOptional(TAG_PROMPT);
            Optional<VerificationStatus> status = readStatus();
            List<ArticleSummary> results = searchService.search(
                    signedInUser,
                    new SearchCriteria(keyword, categoryId.orElse(null), tag, status.orElse(null)));
            printResults(results);
            openSelectedResult(signedInUser, results);
        } catch (ValidationException | AuthorizationException | DataAccessException failure) {
            console.print(failure.getMessage());
            console.print("");
        }
    }

    private void openSelectedResult(User signedInUser, List<ArticleSummary> results) {
        if (results.isEmpty()) {
            return;
        }
        OptionalInt selectedId = ListedIdPrompt.read(
                console, ListedIdPrompt.OPEN_ARTICLE_PROMPT, displayedIds(results));
        if (selectedId.isPresent()) {
            openArticleFlow.openById(signedInUser, selectedId.getAsInt());
        }
    }

    private static Set<Integer> displayedIds(List<ArticleSummary> results) {
        Set<Integer> ids = new LinkedHashSet<>();
        for (ArticleSummary result : results) {
            ids.add(result.id());
        }
        return ids;
    }

    private Optional<Integer> readCategoryId(User signedInUser) {
        List<Category> available = categoryService.listCategoriesForAuthoring(signedInUser);
        if (available.isEmpty()) {
            return Optional.empty();
        }
        printCategories(available);
        while (true) {
            String rawChoice = console.readOptional(TECHNOLOGY_PROMPT);
            if (rawChoice.isEmpty()) {
                return Optional.empty();
            }
            Optional<Integer> categoryId = selectedCategoryId(rawChoice, available);
            if (categoryId.isPresent()) {
                return categoryId;
            }
        }
    }

    private void printCategories(List<Category> available) {
        for (int index = 0; index < available.size(); index++) {
            console.print((index + 1) + ". " + available.get(index).name());
        }
    }

    private Optional<Integer> selectedCategoryId(String rawChoice, List<Category> available) {
        try {
            int choice = Integer.parseInt(rawChoice);
            if (choice < 1 || choice > available.size()) {
                console.print(INVALID_OPTION_MESSAGE);
                return Optional.empty();
            }
            return Optional.of(available.get(choice - 1).id());
        } catch (NumberFormatException invalidNumber) {
            console.print(INVALID_NUMBER_MESSAGE);
            return Optional.empty();
        }
    }

    private Optional<VerificationStatus> readStatus() {
        console.print(ANY_STATUS_OPTION);
        console.print(VERIFIED_STATUS_OPTION);
        console.print(UNVERIFIED_STATUS_OPTION);
        while (true) {
            String rawChoice = console.readOptional(STATUS_PROMPT);
            if (rawChoice.isEmpty() || "1".equals(rawChoice)) {
                return Optional.empty();
            }
            if ("2".equals(rawChoice)) {
                return Optional.of(VerificationStatus.VERIFIED);
            }
            if ("3".equals(rawChoice)) {
                return Optional.of(VerificationStatus.UNVERIFIED);
            }
            printInvalidStatusChoice(rawChoice);
        }
    }

    private void printInvalidStatusChoice(String rawChoice) {
        try {
            Integer.parseInt(rawChoice);
            console.print(INVALID_OPTION_MESSAGE);
        } catch (NumberFormatException invalidNumber) {
            console.print(INVALID_NUMBER_MESSAGE);
        }
    }

    private void printResults(List<ArticleSummary> results) {
        if (results.isEmpty()) {
            console.print(NO_RESULTS_MESSAGE);
            console.print("");
            return;
        }
        List<List<String>> rows = new ArrayList<>();
        for (ArticleSummary result : results) {
            rows.add(tableRow(result));
        }
        for (String line : TableFormatter.format(TABLE_COLUMNS, rows)) {
            console.print(line);
        }
        console.print("");
    }

    private static List<String> tableRow(ArticleSummary result) {
        return List.of(
                String.valueOf(result.id()),
                TableFormatter.truncate(result.title(), MAX_TITLE_WIDTH),
                result.technology(),
                String.valueOf(result.status()),
                formatAverageRating(result.averageRating()),
                String.valueOf(result.ratingCount()),
                String.valueOf(result.encounterCount()));
    }

    private static String formatAverageRating(Optional<Double> averageRating) {
        return averageRating.map(value -> String.format(Locale.ROOT, "%.1f", value)).orElse("");
    }
}
