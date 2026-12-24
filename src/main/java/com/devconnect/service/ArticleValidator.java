package com.devconnect.service;

import com.devconnect.dto.ArticleDraft;
import com.devconnect.dto.SnippetDraft;
import com.devconnect.dto.SolutionDraft;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.CategoryRepository;
import java.util.List;
import java.util.Objects;

/**
 * Checks a new-article draft before any persistence runs.
 */
public final class ArticleValidator {

    static final String DRAFT_REQUIRED = "Article draft is required.";
    static final String TITLE_REQUIRED = "Title is required.";
    static final String CATEGORY_REQUIRED = "Category is required.";
    static final String CATEGORY_INVALID = "A valid category is required.";
    static final String PROBLEM_REQUIRED = "Problem description is required.";
    static final String STEPS_REQUIRED = "Troubleshooting steps are required.";
    static final String SOLUTION_REQUIRED = "At least one solution is required.";
    static final String SOLUTION_MISSING = "Article solutions cannot contain a missing solution.";
    static final String SOLUTION_TITLE_REQUIRED = "Solution title is required.";
    static final String SOLUTION_EXPLANATION_REQUIRED = "Solution explanation is required.";
    static final String SNIPPET_MISSING = "Solution snippets cannot contain a missing snippet.";
    static final String SNIPPET_LANGUAGE_REQUIRED = "Code snippet language is required.";
    static final String SNIPPET_CODE_REQUIRED = "Code snippet code is required.";

    private final CategoryRepository categories;

    public ArticleValidator(CategoryRepository categories) {
        this.categories = Objects.requireNonNull(categories, "categories");
    }

    public void validate(ArticleDraft draft) {
        ArticleDraft incoming = requireDraft(draft);
        requireText(incoming.title(), TITLE_REQUIRED);
        requireValidCategory(incoming.categoryId());
        requireText(incoming.problemDescription(), PROBLEM_REQUIRED);
        requireText(incoming.troubleshootingSteps(), STEPS_REQUIRED);
        requireSolutions(incoming.solutions());
    }

    private void requireValidCategory(Integer categoryId) {
        if (categoryId == null || categoryId <= 0) {
            throw new ValidationException(CATEGORY_REQUIRED);
        }
        if (categories.findById(categoryId).isEmpty()) {
            throw new ValidationException(CATEGORY_INVALID);
        }
    }

    private static void requireSolutions(List<SolutionDraft> solutions) {
        if (solutions == null || solutions.isEmpty()) {
            throw new ValidationException(SOLUTION_REQUIRED);
        }
        for (SolutionDraft solution : solutions) {
            requireSolution(solution);
        }
    }

    private static void requireSolution(SolutionDraft solution) {
        if (solution == null) {
            throw new ValidationException(SOLUTION_MISSING);
        }
        requireText(solution.title(), SOLUTION_TITLE_REQUIRED);
        requireText(solution.explanation(), SOLUTION_EXPLANATION_REQUIRED);
        requireSnippets(solution.snippets());
    }

    private static void requireSnippets(List<SnippetDraft> snippets) {
        if (snippets == null) {
            return;
        }
        for (SnippetDraft snippet : snippets) {
            requireSnippet(snippet);
        }
    }

    private static void requireSnippet(SnippetDraft snippet) {
        if (snippet == null) {
            throw new ValidationException(SNIPPET_MISSING);
        }
        requireText(snippet.language(), SNIPPET_LANGUAGE_REQUIRED);
        requireText(snippet.codeText(), SNIPPET_CODE_REQUIRED);
    }

    private static ArticleDraft requireDraft(ArticleDraft draft) {
        if (draft == null) {
            throw new ValidationException(DRAFT_REQUIRED);
        }
        return draft;
    }

    private static void requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(message);
        }
    }
}
