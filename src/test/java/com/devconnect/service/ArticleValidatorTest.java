package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.devconnect.domain.Category;
import com.devconnect.dto.ArticleDraft;
import com.devconnect.dto.SnippetDraft;
import com.devconnect.dto.SolutionDraft;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.memory.InMemoryCategoryRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ArticleValidatorTest {

    private ArticleValidator validator;
    private int sqlCategoryId;

    @BeforeEach
    void setUp() {
        InMemoryCategoryRepository categories = new InMemoryCategoryRepository();
        sqlCategoryId = categories.save(new Category(0, "SQL")).id();
        validator = new ArticleValidator(categories);
    }

    @Test
    void completeDraftPassesValidation() {
        assertDoesNotThrow(() -> validator.validate(ArticleCreationFixtures.completeDraft(sqlCategoryId)));
    }

    @Test
    void missingTitleIsRejected() {
        ArticleDraft draft = draftWithTitle("  ");

        ValidationException exception = assertThrows(ValidationException.class, () -> validator.validate(draft));

        assertEquals(ArticleValidator.TITLE_REQUIRED, exception.getMessage());
    }

    @Test
    void missingCategoryIsRejected() {
        ArticleDraft draft = new ArticleDraft(
                "Nightly batch deadlock",
                null,
                "Two updates wait on each other.",
                "",
                "",
                "Lock the parent row first.",
                List.of(),
                List.of(ArticleCreationFixtures.solutionWithoutSnippets()));

        ValidationException exception = assertThrows(ValidationException.class, () -> validator.validate(draft));

        assertEquals(ArticleValidator.CATEGORY_REQUIRED, exception.getMessage());
    }

    @Test
    void unknownCategoryIsRejected() {
        ArticleDraft draft = ArticleCreationFixtures.completeDraft(99);

        ValidationException exception = assertThrows(ValidationException.class, () -> validator.validate(draft));

        assertEquals(ArticleValidator.CATEGORY_INVALID, exception.getMessage());
    }

    @Test
    void missingProblemDescriptionIsRejected() {
        ArticleDraft draft = new ArticleDraft(
                "Nightly batch deadlock",
                sqlCategoryId,
                " ",
                "",
                "",
                "Lock the parent row first.",
                List.of(),
                List.of(ArticleCreationFixtures.solutionWithoutSnippets()));

        ValidationException exception = assertThrows(ValidationException.class, () -> validator.validate(draft));

        assertEquals(ArticleValidator.PROBLEM_REQUIRED, exception.getMessage());
    }

    @Test
    void missingTroubleshootingStepsAreRejected() {
        ArticleDraft draft = new ArticleDraft(
                "Nightly batch deadlock",
                sqlCategoryId,
                "Two updates wait on each other.",
                "",
                "",
                "",
                List.of(),
                List.of(ArticleCreationFixtures.solutionWithoutSnippets()));

        ValidationException exception = assertThrows(ValidationException.class, () -> validator.validate(draft));

        assertEquals(ArticleValidator.STEPS_REQUIRED, exception.getMessage());
    }

    @Test
    void missingSolutionIsRejected() {
        ArticleDraft draft = ArticleCreationFixtures.completeDraft(sqlCategoryId, List.of(), List.of());

        ValidationException exception = assertThrows(ValidationException.class, () -> validator.validate(draft));

        assertEquals(ArticleValidator.SOLUTION_REQUIRED, exception.getMessage());
    }

    @Test
    void solutionWithoutTitleIsRejected() {
        ArticleDraft draft = ArticleCreationFixtures.completeDraft(
                sqlCategoryId,
                List.of(),
                List.of(new SolutionDraft(" ", "Acquire locks from parent to child.", List.of())));

        ValidationException exception = assertThrows(ValidationException.class, () -> validator.validate(draft));

        assertEquals(ArticleValidator.SOLUTION_TITLE_REQUIRED, exception.getMessage());
    }

    @Test
    void solutionWithoutExplanationIsRejected() {
        ArticleDraft draft = ArticleCreationFixtures.completeDraft(
                sqlCategoryId,
                List.of(),
                List.of(new SolutionDraft("Lock tables in a fixed order", "", List.of())));

        ValidationException exception = assertThrows(ValidationException.class, () -> validator.validate(draft));

        assertEquals(ArticleValidator.SOLUTION_EXPLANATION_REQUIRED, exception.getMessage());
    }

    @Test
    void snippetWithoutLanguageIsRejected() {
        ArticleDraft draft = ArticleCreationFixtures.completeDraft(
                sqlCategoryId,
                List.of(),
                List.of(ArticleCreationFixtures.solutionWithSnippets(
                        new SnippetDraft(" ", "LOCK TABLE parent;", ""))));

        ValidationException exception = assertThrows(ValidationException.class, () -> validator.validate(draft));

        assertEquals(ArticleValidator.SNIPPET_LANGUAGE_REQUIRED, exception.getMessage());
    }

    @Test
    void snippetWithoutCodeIsRejected() {
        ArticleDraft draft = ArticleCreationFixtures.completeDraft(
                sqlCategoryId,
                List.of(),
                List.of(ArticleCreationFixtures.solutionWithSnippets(new SnippetDraft("SQL", "  ", ""))));

        ValidationException exception = assertThrows(ValidationException.class, () -> validator.validate(draft));

        assertEquals(ArticleValidator.SNIPPET_CODE_REQUIRED, exception.getMessage());
    }

    @Test
    void nullDraftIsRejected() {
        ValidationException exception = assertThrows(ValidationException.class, () -> validator.validate(null));

        assertEquals(ArticleValidator.DRAFT_REQUIRED, exception.getMessage());
    }

    private ArticleDraft draftWithTitle(String title) {
        return new ArticleDraft(
                title,
                sqlCategoryId,
                "Two updates wait on each other.",
                "",
                "",
                "Lock the parent row first.",
                List.of(),
                List.of(ArticleCreationFixtures.solutionWithoutSnippets()));
    }
}
