package com.devconnect.domain;

import com.devconnect.exception.ValidationException;
import java.time.LocalDateTime;

/**
 * Immutable verification decision recorded by a reviewer.
 * {@code articleId} represents the Article association from the class diagram.
 */
public record Verification(
        int id,
        int articleId,
        VerificationStatus status,
        User reviewer,
        String note,
        LocalDateTime reviewedAt) {

    public Verification {
        if (id < 0) {
            throw new ValidationException("Verification id cannot be negative.");
        }
        if (articleId < 0) {
            throw new ValidationException("Article id cannot be negative.");
        }
        if (status == null) {
            throw new ValidationException("Verification status is required.");
        }
        if (reviewer == null) {
            throw new ValidationException("Reviewer is required.");
        }
        note = requireText(note, "Verification note is required.");
        if (reviewedAt == null) {
            throw new ValidationException("Review time is required.");
        }
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(message);
        }
        return value.trim();
    }
}
