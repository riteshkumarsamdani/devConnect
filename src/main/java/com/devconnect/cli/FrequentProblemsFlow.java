package com.devconnect.cli;

import com.devconnect.domain.Category;
import com.devconnect.domain.User;
import com.devconnect.dto.ArticleSummary;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.CategoryService;
import com.devconnect.service.EncounterService;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Lists frequently encountered problems, optionally filtered by technology,
 * and returns to the caller menu.
 */
public final class FrequentProblemsFlow {

    static final String HEADING = "Frequently encountered problems";
    static final String TECHNOLOGY_PROMPT = "Technology (blank for all): ";
    static final String EMPTY_MESSAGE = "No encounters logged";
    private static final List<String> TABLE_COLUMNS = List.of(
            "ID", "Title", "Technology", "Encounters", "Avg rating", "Status");
    static final String INVALID_NUMBER_MESSAGE = "Please enter a number.";
    static final String INVALID_OPTION_MESSAGE = "Invalid option";

    private final ConsoleIO console;
    private final EncounterService encounterService;
    private final CategoryService categoryService;
    private final OpenArticleFlow openArticleFlow;

    public FrequentProblemsFlow(
            ConsoleIO console,
            EncounterService encounterService,
            CategoryService categoryService,
            OpenArticleFlow openArticleFlow) {
        this.console = Objects.requireNonNull(console, "console");
        this.encounterService = Objects.requireNonNull(encounterService, "encounterService");
        this.categoryService = Objects.requireNonNull(categoryService, "categoryService");
        this.openArticleFlow = Objects.requireNonNull(openArticleFlow, "openArticleFlow");
    }

    public void run(User signedInUser) {
        console.print(InputCancel.FLOW_CANCEL_HINT);
        try {
            Optional<Integer> categoryId = readCategoryId(signedInUser);
            List<ArticleSummary> results = encounterService.getFrequentProblems(signedInUser, categoryId);
            printResults(results);
            openSelectedResult(signedInUser, results);
        } catch (InputCancel.CancelledInputException cancelled) {
            InputCancel.printCancelled(console);
        } catch (AuthorizationException | ValidationException | DataAccessException failure) {
            console.print(failure.getMessage());
            console.print("");
        }
    }

    private void openSelectedResult(User signedInUser, List<ArticleSummary> results) {
        if (results.isEmpty()) {
            return;
        }
        OptionalInt selectedId = ListedIdPrompt.read(
                console,
                ListedIdPrompt.OPEN_ARTICLE_PROMPT,
                ListedIdPrompt.displayedIds(results, ArticleSummary::id));
        if (selectedId.isPresent()) {
            openArticleFlow.openById(signedInUser, selectedId.getAsInt());
        }
    }

    private Optional<Integer> readCategoryId(User signedInUser) {
        List<Category> available = categoryService.listCategoriesForAuthoring(signedInUser);
        if (available.isEmpty()) {
            return Optional.empty();
        }
        printCategories(available);
        while (true) {
            String rawChoice = ConsolePrompts.readCancellableOptional(console, TECHNOLOGY_PROMPT);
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

    private void printResults(List<ArticleSummary> results) {
        if (results.isEmpty()) {
            console.print(EMPTY_MESSAGE);
            console.print("");
            return;
        }
        console.print(HEADING);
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
                TableFormatter.truncate(result.title(), TableFormatter.MAX_TEXT_WIDTH),
                result.technology(),
                String.valueOf(result.encounterCount()),
                formatAverageRating(result.averageRating()),
                String.valueOf(result.status()));
    }

    private static String formatAverageRating(Optional<Double> averageRating) {
        return averageRating.map(value -> String.format(Locale.ROOT, "%.1f", value)).orElse("");
    }
}
