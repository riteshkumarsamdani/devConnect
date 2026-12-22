package com.devconnect.domain;

import com.devconnect.exception.ValidationException;
import java.time.LocalDate;

/**
 * One calendar-day record that a user hit the problem described by an article.
 * {@code articleId} represents the Article association from the class diagram.
 */
public record Encounter(
        int id,
        int articleId,
        User user,
        LocalDate encounteredOn) {

    public Encounter {
        if (id < 0) {
            throw new ValidationException("Encounter id cannot be negative.");
        }
        if (articleId < 0) {
            throw new ValidationException("Article id cannot be negative.");
        }
        if (user == null) {
            throw new ValidationException("Encounter user is required.");
        }
        if (encounteredOn == null) {
            throw new ValidationException("Encounter date is required.");
        }
    }
}
