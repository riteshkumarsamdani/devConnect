package com.devconnect.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.devconnect.exception.ValidationException;

import org.junit.jupiter.api.Test;

class TagTest {

    @Test
    void normalizeTrimsLeadingAndTrailingWhitespace() {
        String normalized = Tag.normalize("  deadlock  ");

        assertEquals("deadlock", normalized);
    }

    @Test
    void normalizeCollapsesRepeatedInternalWhitespace() {
        String normalized = Tag.normalize("lock   order");

        assertEquals("lock order", normalized);
    }

    @Test
    void normalizeTreatsCaseDifferencesAsEquivalent() {
        String paddedMixedCase = Tag.normalize(" Deadlock ");
        String lowerCase = Tag.normalize("deadlock");

        assertEquals(paddedMixedCase, lowerCase);
    }

    @Test
    void normalizeRejectsBlankInput() {
        assertThrows(ValidationException.class, () -> Tag.normalize("   "));
        assertThrows(ValidationException.class, () -> Tag.normalize(null));
    }

    @Test
    void constructorKeepsDisplaySpellingSeparateFromTheComparisonKey() {
        Tag tag = new Tag(1, " Deadlock ");

        assertEquals("Deadlock", tag.name());
        assertEquals("deadlock", Tag.normalize(tag.name()));
    }
}
