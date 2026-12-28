package com.devconnect.cli;

import com.devconnect.domain.Article;
import com.devconnect.domain.Category;
import com.devconnect.domain.User;
import com.devconnect.dto.ArticleDraft;
import com.devconnect.dto.SnippetDraft;
import com.devconnect.dto.SolutionDraft;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.ArticleService;
import com.devconnect.service.CategoryService;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Collects a new article from the console and asks {@link ArticleService} to save it.
 */
public final class CreateArticleFlow {

    static final String HEADING = "Create article";
    static final String SAVED_PREFIX = "Article saved. Id: ";
    static final String NO_CATEGORIES = "No technology categories are available.";
    static final String INVALID_CATEGORY = "Please choose a category from the list.";
    static final String INVALID_YES_NO = "Please enter y or n.";
    static final String TITLE_REQUIRED = "Title is required.";
    static final String PROBLEM_REQUIRED = "Problem description is required.";
    static final String STEPS_REQUIRED = "Troubleshooting steps are required.";
    static final String SOLUTION_TITLE_REQUIRED = "Solution title is required.";
    static final String SOLUTION_EXPLANATION_REQUIRED = "Solution explanation is required.";
    static final String SNIPPET_LANGUAGE_REQUIRED = "Code snippet language is required.";
    private static final String TITLE_PROMPT = "Title: ";
    private static final String CATEGORY_PROMPT = "Category number: ";
    private static final String PROBLEM_PROMPT = "Problem description: ";
    private static final String ENVIRONMENT_PROMPT = "Environment (optional): ";
    private static final String ROOT_CAUSE_PROMPT = "Root cause (optional): ";
    private static final String STEPS_PROMPT = "Troubleshooting steps: ";
    private static final String TAG_PROMPT = "Tag (leave blank to finish): ";
    private static final String SOLUTION_TITLE_PROMPT = "Solution title: ";
    private static final String SOLUTION_EXPLANATION_PROMPT = "Solution explanation: ";
    private static final String ADD_SNIPPET_PROMPT = "Add a code snippet to this solution? (y/n): ";
    private static final String SNIPPET_LANGUAGE_PROMPT = "Snippet language: ";
    private static final String SNIPPET_EXPLANATION_PROMPT = "Snippet explanation (optional): ";
    private static final String ADD_SOLUTION_PROMPT = "Add another solution? (y/n): ";

    private final ConsoleIO console;
    private final ArticleService articleService;
    private final CategoryService categoryService;

    public CreateArticleFlow(
            ConsoleIO console, ArticleService articleService, CategoryService categoryService) {
        this.console = Objects.requireNonNull(console, "console");
        this.articleService = Objects.requireNonNull(articleService, "articleService");
        this.categoryService = Objects.requireNonNull(categoryService, "categoryService");
    }

    public void run(User actor) {
        console.print(HEADING);
        console.print(InputCancel.FLOW_CANCEL_HINT);
        List<Category> availableCategories;
        try {
            availableCategories = categoryService.listCategoriesForAuthoring(actor);
        } catch (AuthorizationException | ValidationException | DataAccessException failure) {
            console.print(failure.getMessage());
            console.print("");
            return;
        }
        if (availableCategories.isEmpty()) {
            console.print(NO_CATEGORIES);
            console.print("");
            return;
        }
        try {
            ArticleDraft draft = collectDraft(availableCategories);
            saveDraft(actor, draft);
        } catch (InputCancel.CancelledInputException cancelled) {
            InputCancel.printCancelled(console);
        }
    }

    private ArticleDraft collectDraft(List<Category> availableCategories) {
        String title = readRequired(TITLE_PROMPT, TITLE_REQUIRED);
        Integer categoryId = readCategoryId(availableCategories);
        String problemDescription = readRequired(PROBLEM_PROMPT, PROBLEM_REQUIRED);
        String environment = readOptional(ENVIRONMENT_PROMPT);
        String rootCause = readOptional(ROOT_CAUSE_PROMPT);
        String troubleshootingSteps = readRequired(STEPS_PROMPT, STEPS_REQUIRED);
        List<String> tags = readTags();
        List<SolutionDraft> solutions = readSolutions();
        return new ArticleDraft(
                title,
                categoryId,
                problemDescription,
                environment,
                rootCause,
                troubleshootingSteps,
                tags,
                solutions);
    }

    private Integer readCategoryId(List<Category> availableCategories) {
        printCategories(availableCategories);
        while (true) {
            String rawChoice = console.readLine(CATEGORY_PROMPT);
            abortIfCancelled(rawChoice);
            Integer selection = parseInteger(rawChoice);
            if (selection != null && isValidSelection(selection, availableCategories.size())) {
                return availableCategories.get(selection - 1).id();
            }
            if (selection == null) {
                console.print(ConsoleIO.ENTER_A_NUMBER_MESSAGE);
            } else {
                console.print(INVALID_CATEGORY);
            }
        }
    }

    private void printCategories(List<Category> availableCategories) {
        console.print("Technology category:");
        for (int index = 0; index < availableCategories.size(); index++) {
            Category category = availableCategories.get(index);
            console.print((index + 1) + ". " + category.name());
        }
    }

    private List<String> readTags() {
        List<String> tags = new ArrayList<>();
        while (true) {
            String tag = readOptional(TAG_PROMPT);
            if (tag.isEmpty()) {
                return tags;
            }
            tags.add(tag);
        }
    }

    private List<SolutionDraft> readSolutions() {
        List<SolutionDraft> solutions = new ArrayList<>();
        solutions.add(readSolution());
        while (readYesNo(ADD_SOLUTION_PROMPT)) {
            solutions.add(readSolution());
        }
        return solutions;
    }

    private SolutionDraft readSolution() {
        String title = readRequired(SOLUTION_TITLE_PROMPT, SOLUTION_TITLE_REQUIRED);
        String explanation = readRequired(SOLUTION_EXPLANATION_PROMPT, SOLUTION_EXPLANATION_REQUIRED);
        return new SolutionDraft(title, explanation, readSnippets());
    }

    private List<SnippetDraft> readSnippets() {
        List<SnippetDraft> snippets = new ArrayList<>();
        while (readYesNo(ADD_SNIPPET_PROMPT)) {
            snippets.add(readSnippet());
        }
        return snippets;
    }

    private SnippetDraft readSnippet() {
        String language = readRequired(SNIPPET_LANGUAGE_PROMPT, SNIPPET_LANGUAGE_REQUIRED);
        String codeText = MultiLineInput.readMultiLineCode(console);
        String explanation = readOptional(SNIPPET_EXPLANATION_PROMPT);
        return new SnippetDraft(language, codeText, explanation);
    }

    private boolean readYesNo(String prompt) {
        while (true) {
            String rawAnswer = console.readLine(prompt);
            abortIfCancelled(rawAnswer);
            String answer = rawAnswer.trim().toLowerCase(Locale.ROOT);
            if (answer.equals("y") || answer.equals("yes")) {
                return true;
            }
            if (answer.equals("n") || answer.equals("no") || answer.isEmpty()) {
                return false;
            }
            console.print(INVALID_YES_NO);
        }
    }

    private String readRequired(String prompt, String requiredMessage) {
        while (true) {
            String value = console.readLine(prompt);
            abortIfCancelled(value);
            if (value != null && !value.isBlank()) {
                return value;
            }
            console.print(requiredMessage);
        }
    }

    private String readOptional(String prompt) {
        String value = console.readLine(prompt);
        abortIfCancelled(value);
        return value.trim();
    }

    private static void abortIfCancelled(String value) {
        if (InputCancel.isCancel(value)) {
            throw InputCancel.cancelled();
        }
    }

    private void saveDraft(User actor, ArticleDraft draft) {
        try {
            Article saved = articleService.createArticle(actor, draft);
            console.print(SAVED_PREFIX + saved.id());
            console.print("");
        } catch (ValidationException | AuthorizationException | DataAccessException failure) {
            console.print(failure.getMessage());
            console.print("");
        }
    }

    private static Integer parseInteger(String rawChoice) {
        try {
            return Integer.valueOf(rawChoice.trim());
        } catch (NumberFormatException invalidNumber) {
            return null;
        }
    }

    private static boolean isValidSelection(int selection, int optionCount) {
        return selection >= 1 && selection <= optionCount;
    }
}
