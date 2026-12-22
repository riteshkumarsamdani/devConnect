package com.devconnect.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.devconnect.exception.ValidationException;

import org.junit.jupiter.api.Test;

class CategoryTest {

    @Test
    void normalizeNameTreatsTrimAndCaseDifferencesAsEquivalent() {
        assertEquals(Category.normalizeName(" SQL "), Category.normalizeName("sql"));
    }

    @Test
    void normalizeNameRejectsBlankInput() {
        assertThrows(ValidationException.class, () -> Category.normalizeName("  "));
        assertThrows(ValidationException.class, () -> new Category(1, null));
    }
}
