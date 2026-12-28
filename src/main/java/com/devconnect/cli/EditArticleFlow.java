package com.devconnect.cli;

import com.devconnect.domain.Article;
import com.devconnect.domain.Solution;
import com.devconnect.domain.Tag;
import com.devconnect.domain.User;
import com.devconnect.dto.ArticleEdit;
import com.devconnect.dto.SnippetDraft;
import com.devconnect.dto.SolutionDraft;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.ArticleService;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Runs the article edit submenu: edit text, add a solution or snippet, edit solution text, or add tags.
 */
public final class EditArticleFlow {

    static final String HEADING = "Edit article";
    static final String UPDATED_PREFIX = "Article updated. Version: ";
    static final String EDIT_TEXT_LABEL = "Edit text";
    static final String ADD_SOLUTION_LABEL = "Add solution";
    static final String ADD_SNIPPET_LABEL = "Add snippet";
    static final String EDIT_SOLUTION_LABEL = "Edit solution text";
    static final String ADD_TAGS_LABEL = "Add tags";
    static final String BACK_LABEL = "Back";
    static final String NO_SOLUTIONS_MESSAGE = "No solutions available.";
    static final String INVALID_OPTION_MESSAGE = "Invalid option";
    static final String INVALID_YES_NO = "Please enter y or n.";
    private static final String KEEP_HINT = " (press Enter to keep current)";
    private static final String EMPTY_VALUE = "(empty)";
    private static final String NONE_VALUE = "(none)";
    private static final String TITLE_LABEL = "title";
    private static final String PROBLEM_LABEL = "problem description";
    private static final String ENVIRONMENT_LABEL = "environment";
    private static final String ROOT_CAUSE_LABEL = "root cause";
    private static final String STEPS_LABEL = "troubleshooting steps";
    private static final String EXPLANATION_LABEL = "explanation";
    private static final String TITLE_FIELD = "Title";
    private static final String PROBLEM_FIELD = "Problem description";
    private static final String ENVIRONMENT_FIELD = "Environment";
    private static final String ROOT_CAUSE_FIELD = "Root cause";
    private static final String STEPS_FIELD = "Troubleshooting steps";
    private static final String EXPLANATION_FIELD = "Explanation";
    private static final String CHANGE_NOTE_PROMPT = "Change note: ";
    private static final String SOLUTION_TITLE_PROMPT = "Solution title: ";
    private static final String SOLUTION_EXPLANATION_PROMPT = "Solution explanation: ";
    private static final String ADD_SNIPPET_PROMPT = "Add a code snippet? (y/n): ";
    private static final String SNIPPET_LANGUAGE_PROMPT = "Snippet language: ";
    private static final String SNIPPET_EXPLANATION_PROMPT = "Snippet explanation (optional): ";
    private static final String SOLUTION_NUMBER_PROMPT = "Solution number: ";
    private static final String TAGS_PROMPT = "Tags (comma-separated): ";
    private static final String CURRENT_TAGS_PREFIX = "Current tags: ";

    private final ConsoleIO console;
    private final ArticleService articleService;

    public EditArticleFlow(ConsoleIO console, ArticleService articleService) {
        this.console = Objects.requireNonNull(console, "console");
        this.articleService = Objects.requireNonNull(articleService, "articleService");
    }

    public boolean run(User actor, Article current) {
        Article requiredCurrent = Objects.requireNonNull(current, "current");
        EditArticleMenu menu = new EditArticleMenu(actor, requiredCurrent);
        menu.show();
        return menu.savedAny;
    }

    private ArticleEdit collectEdit(Article current) {
        return new ArticleEdit(
                keptOrReplacement(TITLE_LABEL, TITLE_FIELD, current.title()),
                keptOrReplacement(PROBLEM_LABEL, PROBLEM_FIELD, current.problemDescription()),
                keptOrReplacement(ENVIRONMENT_LABEL, ENVIRONMENT_FIELD, current.environment()),
                keptOrReplacement(ROOT_CAUSE_LABEL, ROOT_CAUSE_FIELD, current.rootCause()),
                keptOrReplacement(STEPS_LABEL, STEPS_FIELD, current.troubleshootingSteps()));
    }

    private String keptOrReplacement(String currentLabel, String fieldName, String currentValue) {
        console.print("Current " + currentLabel + ": " + displayedValue(currentValue));
        String entered = readOptional(fieldName + KEEP_HINT + ": ");
        if (entered.isEmpty()) {
            return currentValue;
        }
        return entered;
    }

    private static String displayedValue(String currentValue) {
        if (currentValue == null || currentValue.isBlank()) {
            return EMPTY_VALUE;
        }
        return currentValue;
    }

    private SolutionDraft readSolution() {
        String title = readOptional(SOLUTION_TITLE_PROMPT);
        String explanation = readOptional(SOLUTION_EXPLANATION_PROMPT);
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
        String language = readLine(SNIPPET_LANGUAGE_PROMPT);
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

    private void printSolutions(List<Solution> solutions) {
        for (int index = 0; index < solutions.size(); index++) {
            console.print((index + 1) + ". " + solutions.get(index).title());
        }
    }

    private int readSolutionChoice(List<Solution> solutions) {
        while (true) {
            String rawChoice = console.readLine(SOLUTION_NUMBER_PROMPT);
            abortIfCancelled(rawChoice);
            Integer selection = parseInteger(rawChoice);
            if (selection == null) {
                console.print(ConsoleIO.ENTER_A_NUMBER_MESSAGE);
                continue;
            }
            if (selection >= 1 && selection <= solutions.size()) {
                return selection;
            }
            console.print(INVALID_OPTION_MESSAGE);
        }
    }

    private List<String> readTagNames() {
        String entered = readOptional(TAGS_PROMPT);
        if (entered.isEmpty()) {
            return List.of();
        }
        List<String> tagNames = new ArrayList<>();
        for (String tagName : entered.split(",")) {
            tagNames.add(tagName.trim());
        }
        return tagNames;
    }

    private String readOptional(String prompt) {
        String value = console.readLine(prompt);
        abortIfCancelled(value);
        return value.trim();
    }

    private String readLine(String prompt) {
        String value = console.readLine(prompt);
        abortIfCancelled(value);
        return value;
    }

    private static void abortIfCancelled(String value) {
        if (InputCancel.isCancel(value)) {
            throw InputCancel.cancelled();
        }
    }

    private static Integer parseInteger(String rawChoice) {
        try {
            return Integer.valueOf(rawChoice.trim());
        } catch (NumberFormatException invalidNumber) {
            return null;
        }
    }

    private static String displayedTags(List<Tag> tags) {
        if (tags.isEmpty()) {
            return NONE_VALUE;
        }
        List<String> names = new ArrayList<>();
        for (Tag tag : tags) {
            names.add(tag.name());
        }
        return String.join(", ", names);
    }

    private final class EditArticleMenu extends AbstractMenu {

        private final User actor;
        private Article currentArticle;
        private boolean savedAny;

        private EditArticleMenu(User actor, Article currentArticle) {
            super(console);
            this.actor = actor;
            this.currentArticle = currentArticle;
        }

        @Override
        protected String title() {
            return HEADING;
        }

        @Override
        protected List<MenuOption> options() {
            return List.of(
                    new MenuOption(EDIT_TEXT_LABEL, this::editText),
                    new MenuOption(ADD_SOLUTION_LABEL, this::addSolution),
                    new MenuOption(ADD_SNIPPET_LABEL, this::addSnippet),
                    new MenuOption(EDIT_SOLUTION_LABEL, this::editSolutionText),
                    new MenuOption(ADD_TAGS_LABEL, this::addTags),
                    new MenuOption(BACK_LABEL, () -> false));
        }

        private boolean editText() {
            return save(() -> {
                ArticleEdit edit = collectEdit(currentArticle);
                String changeNote = readOptional(CHANGE_NOTE_PROMPT);
                return articleService.editArticle(actor, currentArticle.id(), edit, changeNote);
            });
        }

        private boolean addSolution() {
            return save(() -> {
                SolutionDraft draft = readSolution();
                String changeNote = readOptional(CHANGE_NOTE_PROMPT);
                return articleService.addSolution(actor, currentArticle.id(), draft, changeNote);
            });
        }

        private boolean addSnippet() {
            if (currentArticle.solutions().isEmpty()) {
                console.print(NO_SOLUTIONS_MESSAGE);
                console.print("");
                return true;
            }
            return save(() -> {
                printSolutions(currentArticle.solutions());
                int choice = readSolutionChoice(currentArticle.solutions());
                int solutionId = currentArticle.solutions().get(choice - 1).id();
                SnippetDraft draft = readSnippet();
                String changeNote = readOptional(CHANGE_NOTE_PROMPT);
                return articleService.addSnippet(actor, currentArticle.id(), solutionId, draft, changeNote);
            });
        }

        private boolean editSolutionText() {
            if (currentArticle.solutions().isEmpty()) {
                console.print(NO_SOLUTIONS_MESSAGE);
                console.print("");
                return true;
            }
            return save(() -> {
                printSolutions(currentArticle.solutions());
                int choice = readSolutionChoice(currentArticle.solutions());
                Solution existing = currentArticle.solutions().get(choice - 1);
                String title = keptOrReplacement(TITLE_LABEL, TITLE_FIELD, existing.title());
                String explanation = keptOrReplacement(EXPLANATION_LABEL, EXPLANATION_FIELD, existing.explanation());
                String changeNote = readOptional(CHANGE_NOTE_PROMPT);
                return articleService.editSolution(
                        actor, currentArticle.id(), existing.id(), title, explanation, changeNote);
            });
        }

        private boolean addTags() {
            return save(() -> {
                console.print(CURRENT_TAGS_PREFIX + displayedTags(currentArticle.tags()));
                List<String> tagNames = readTagNames();
                String changeNote = readOptional(CHANGE_NOTE_PROMPT);
                return articleService.addTags(actor, currentArticle.id(), tagNames, changeNote);
            });
        }

        private boolean save(SaveAction action) {
            try {
                Article updated = action.save();
                currentArticle = updated;
                savedAny = true;
                console.print(UPDATED_PREFIX + updated.currentVersion());
                console.print("");
            } catch (InputCancel.CancelledInputException cancelled) {
                InputCancel.printCancelled(console);
            } catch (ValidationException
                    | AuthorizationException
                    | NotFoundException
                    | DataAccessException failure) {
                console.print(failure.getMessage());
                console.print("");
            }
            return true;
        }
    }

    @FunctionalInterface
    private interface SaveAction {
        Article save();
    }
}
