package com.devconnect.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.devconnect.dto.KnowledgeBaseSummary.CategoryCount;
import com.devconnect.dto.KnowledgeBaseSummary.TopEncounteredArticle;
import com.devconnect.exception.ValidationException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class KnowledgeBaseSummaryTest {

    @Test
    void constructorCopiesCategoryAndTopEncounteredLists() {
        List<CategoryCount> counts = new ArrayList<>();
        counts.add(new CategoryCount(" SQL ", 2));
        List<TopEncounteredArticle> top = new ArrayList<>();
        top.add(new TopEncounteredArticle(1, " Nightly batch deadlock ", " SQL ", 3));

        KnowledgeBaseSummary summary = new KnowledgeBaseSummary(2, 1, 1, counts, top);
        counts.clear();
        top.clear();

        assertEquals(List.of(new CategoryCount("SQL", 2)), summary.countsByCategory());
        assertEquals(
                List.of(new TopEncounteredArticle(1, "Nightly batch deadlock", "SQL", 3)),
                summary.topEncountered());
    }

    @Test
    void constructorRejectsNegativeTotals() {
        ValidationException total = assertThrows(
                ValidationException.class,
                () -> new KnowledgeBaseSummary(-1, 0, 0, List.of(), List.of()));
        ValidationException verified = assertThrows(
                ValidationException.class,
                () -> new KnowledgeBaseSummary(0, -1, 0, List.of(), List.of()));
        ValidationException unverified = assertThrows(
                ValidationException.class,
                () -> new KnowledgeBaseSummary(0, 0, -1, List.of(), List.of()));

        assertEquals("Total articles cannot be negative.", total.getMessage());
        assertEquals("Verified count cannot be negative.", verified.getMessage());
        assertEquals("Unverified count cannot be negative.", unverified.getMessage());
    }

    @Test
    void constructorRejectsNullCategoryOrTopEncounteredLists() {
        assertThrows(
                NullPointerException.class,
                () -> new KnowledgeBaseSummary(0, 0, 0, null, List.of()));
        assertThrows(
                NullPointerException.class,
                () -> new KnowledgeBaseSummary(0, 0, 0, List.of(), null));
    }

    @Test
    void categoryCountRejectsBlankTechnologyAndNegativeArticleCount() {
        ValidationException blank = assertThrows(
                ValidationException.class, () -> new CategoryCount("  ", 0));
        ValidationException negative = assertThrows(
                ValidationException.class, () -> new CategoryCount("SQL", -1));

        assertEquals("Technology is required.", blank.getMessage());
        assertEquals("Article count cannot be negative.", negative.getMessage());
    }

    @Test
    void topEncounteredArticleRejectsInvalidIdentityAndEncounterCount() {
        ValidationException id = assertThrows(
                ValidationException.class,
                () -> new TopEncounteredArticle(0, "Nightly batch deadlock", "SQL", 1));
        ValidationException title = assertThrows(
                ValidationException.class, () -> new TopEncounteredArticle(1, "  ", "SQL", 1));
        ValidationException technology = assertThrows(
                ValidationException.class,
                () -> new TopEncounteredArticle(1, "Nightly batch deadlock", " ", 1));
        ValidationException encounters = assertThrows(
                ValidationException.class,
                () -> new TopEncounteredArticle(1, "Nightly batch deadlock", "SQL", 0));

        assertEquals("Article id must be positive.", id.getMessage());
        assertEquals("Article title is required.", title.getMessage());
        assertEquals("Technology is required.", technology.getMessage());
        assertEquals("Encounter count must be at least 1.", encounters.getMessage());
    }
}
