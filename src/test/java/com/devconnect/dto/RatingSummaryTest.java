package com.devconnect.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.exception.ValidationException;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class RatingSummaryTest {

    @Test
    void noneIsAValidEmptySummary() {
        RatingSummary summary = RatingSummary.none();

        assertEquals(0, summary.ratingCount());
        assertTrue(summary.averageScore().isEmpty());
    }

    @Test
    void constructorAcceptsASummaryWithRatings() {
        RatingSummary summary = new RatingSummary(Optional.of(4.5), 2);

        assertEquals(2, summary.ratingCount());
        assertEquals(4.5, summary.averageScore().orElseThrow());
    }

    @Test
    void constructorRejectsANegativeRatingCount() {
        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> new RatingSummary(Optional.empty(), -1));

        assertEquals("Rating count cannot be negative.", exception.getMessage());
    }

    @Test
    void constructorRejectsAnEmptyAverageWhenRatingsExist() {
        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> new RatingSummary(Optional.empty(), 1));

        assertEquals("A rated article requires an average score.", exception.getMessage());
    }

    @Test
    void constructorRejectsAPresentAverageWhenThereAreNoRatings() {
        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> new RatingSummary(Optional.of(4.0), 0));

        assertEquals("An unrated article cannot have an average score.", exception.getMessage());
    }

    @Test
    void constructorRejectsANullAverageScore() {
        ValidationException exception = assertThrows(
                ValidationException.class,
                () -> new RatingSummary(null, 0));

        assertEquals("Average score is required.", exception.getMessage());
    }
}
