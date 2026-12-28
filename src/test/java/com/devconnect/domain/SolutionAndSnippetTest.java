package com.devconnect.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.devconnect.exception.ValidationException;
import java.util.List;

import org.junit.jupiter.api.Test;

class SolutionAndSnippetTest {

    @Test
    void solutionRejectsBlankTitle() {
        assertThrows(
                ValidationException.class,
                () -> new Solution(
                        1,
                        "  ",
                        "Use a fixed lock order.",
                        DomainFixtures.developer(),
                        DomainFixtures.CREATED_AT,
                        List.of()));
    }

    @Test
    void solutionRejectsBlankExplanation() {
        assertThrows(
                ValidationException.class,
                () -> new Solution(
                        1,
                        "Lock order",
                        " ",
                        DomainFixtures.developer(),
                        DomainFixtures.CREATED_AT,
                        List.of()));
    }

    @Test
    void solutionAcceptsValidTitleAndExplanation() {
        Solution solution = new Solution(
                1,
                "Lock order",
                "Use a fixed lock order.",
                DomainFixtures.developer(),
                DomainFixtures.CREATED_AT,
                List.of());

        assertEquals("Lock order", solution.title());
        assertEquals("Use a fixed lock order.", solution.explanation());
    }

    @Test
    void snippetRejectsBlankLanguage() {
        assertThrows(ValidationException.class, () -> new CodeSnippet(1, " ", "SELECT 1;", "Example query"));
    }

    @Test
    void snippetRejectsBlankCode() {
        assertThrows(ValidationException.class, () -> new CodeSnippet(1, "SQL", "  ", "Example query"));
    }

    @Test
    void snippetAcceptsValidLanguageAndCodeWithOptionalExplanation() {
        CodeSnippet snippet = new CodeSnippet(1, "SQL", "SELECT 1;", null);

        assertEquals("SQL", snippet.language());
        assertEquals("SELECT 1;", snippet.codeText());
        assertEquals("", snippet.explanation());
    }

    @Test
    void snippetPreservesLeadingIndentationOnTheFirstLine() {
        CodeSnippet snippet = new CodeSnippet(1, "SQL", "    LOCK TABLE accounts;", "Lock parent first.");

        assertEquals("    LOCK TABLE accounts;", snippet.codeText());
    }
}
