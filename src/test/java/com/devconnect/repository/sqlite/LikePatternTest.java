package com.devconnect.repository.sqlite;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.devconnect.exception.ValidationException;
import org.junit.jupiter.api.Test;

class LikePatternTest {

    @Test
    void containsTrimsLowercasesAndWrapsTheKeyword() {
        String pattern = LikePattern.contains("  DeadLock  ");

        assertEquals("%deadlock%", pattern);
    }

    @Test
    void containsEscapesPercentAsLiteralText() {
        String pattern = LikePattern.contains("100%");

        assertEquals("%100\\%%", pattern);
    }

    @Test
    void containsEscapesUnderscoreAsLiteralText() {
        String pattern = LikePattern.contains("foo_bar");

        assertEquals("%foo\\_bar%", pattern);
    }

    @Test
    void containsEscapesBackslashAsLiteralText() {
        String pattern = LikePattern.contains("a\\b");

        assertEquals("%a\\\\b%", pattern);
    }

    @Test
    void containsEscapesCombinedLikeMetacharacters() {
        String pattern = LikePattern.contains("a\\b_100%");

        assertEquals("%a\\\\b\\_100\\%%", pattern);
    }

    @Test
    void nullKeywordIsRejected() {
        ValidationException exception =
                assertThrows(ValidationException.class, () -> LikePattern.contains(null));

        assertEquals("Search keyword is required.", exception.getMessage());
    }

    @Test
    void blankKeywordIsRejected() {
        ValidationException exception =
                assertThrows(ValidationException.class, () -> LikePattern.contains("   "));

        assertEquals("Search keyword is required.", exception.getMessage());
    }
}
