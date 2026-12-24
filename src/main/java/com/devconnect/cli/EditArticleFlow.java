package com.devconnect.cli;

import com.devconnect.domain.Article;
import com.devconnect.domain.User;
import com.devconnect.dto.ArticleEdit;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.ArticleService;
import java.util.Objects;

/**
 * Collects replacement body fields for an existing article and asks {@link ArticleService} to save them.
 */
public final class EditArticleFlow {

    static final String HEADING = "Edit article";
    static final String UPDATED_PREFIX = "Article updated. Version: ";
    private static final String KEEP_HINT = " (press Enter to keep current)";
    private static final String EMPTY_VALUE = "(empty)";
    private static final String TITLE_LABEL = "title";
    private static final String PROBLEM_LABEL = "problem description";
    private static final String ENVIRONMENT_LABEL = "environment";
    private static final String ROOT_CAUSE_LABEL = "root cause";
    private static final String STEPS_LABEL = "troubleshooting steps";
    private static final String TITLE_FIELD = "Title";
    private static final String PROBLEM_FIELD = "Problem description";
    private static final String ENVIRONMENT_FIELD = "Environment";
    private static final String ROOT_CAUSE_FIELD = "Root cause";
    private static final String STEPS_FIELD = "Troubleshooting steps";
    private static final String CHANGE_NOTE_PROMPT = "Change note: ";

    private final ConsoleIO console;
    private final ArticleService articleService;

    public EditArticleFlow(ConsoleIO console, ArticleService articleService) {
        this.console = Objects.requireNonNull(console, "console");
        this.articleService = Objects.requireNonNull(articleService, "articleService");
    }

    public boolean run(User actor, Article current) {
        console.print(HEADING);
        try {
            Article requiredCurrent = Objects.requireNonNull(current, "current");
            ArticleEdit edit = collectEdit(requiredCurrent);
            String changeNote = console.readOptional(CHANGE_NOTE_PROMPT);
            return saveEdit(actor, requiredCurrent, edit, changeNote);
        } catch (ValidationException
                | AuthorizationException
                | NotFoundException
                | DataAccessException failure) {
            console.print(failure.getMessage());
            console.print("");
            return false;
        }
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
        String entered = console.readOptional(fieldName + KEEP_HINT + ": ");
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

    private boolean saveEdit(User actor, Article current, ArticleEdit edit, String changeNote) {
        Article updated = articleService.editArticle(actor, current.id(), edit, changeNote);
        console.print(UPDATED_PREFIX + updated.currentVersion());
        console.print("");
        return true;
    }
}
