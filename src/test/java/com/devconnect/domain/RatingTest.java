package com.devconnect.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.devconnect.exception.ValidationException;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

class RatingTest {

    private static final LocalDateTime UPDATED_AT = LocalDateTime.of(2026, 12, 21, 11, 0);

    @Test
    void constructorAcceptsTheLowestAndHighestAllowedScores() {
        Rating lowest = ratingWithScore(1);
        Rating highest = ratingWithScore(5);

        assertEquals(1, lowest.score());
        assertEquals(5, highest.score());
    }

    @Test
    void constructorRejectsScoreZero() {
        ValidationException exception = assertThrows(ValidationException.class, () -> ratingWithScore(0));

        assertEquals("Rating score must be between 1 and 5.", exception.getMessage());
    }

    @Test
    void constructorRejectsScoreSix() {
        ValidationException exception = assertThrows(ValidationException.class, () -> ratingWithScore(6));

        assertEquals("Rating score must be between 1 and 5.", exception.getMessage());
    }

    @Test
    void updateScoreRejectsValuesOutsideTheAllowedRange() {
        Rating rating = ratingWithScore(3);

        assertThrows(ValidationException.class, () -> rating.updateScore(0));
        assertThrows(ValidationException.class, () -> rating.updateScore(6));
        assertEquals(3, rating.score());
    }

    @Test
    void updateScoreAcceptsAValidReplacement() {
        Rating rating = ratingWithScore(2);

        rating.updateScore(4);

        assertEquals(4, rating.score());
    }

    private static Rating ratingWithScore(int score) {
        return new Rating(1, 10, DomainFixtures.developer(), score, UPDATED_AT);
    }
}
