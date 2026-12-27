package com.devconnect.dto;

import com.devconnect.domain.VerificationStatus;
import com.devconnect.exception.ValidationException;
import java.util.Optional;

/**
 * Search and list row for an article. Carries display values only.
 */
public record ArticleSummary(
        int id,
        String title,
        String technology,
        VerificationStatus status,
        Optional<Double> averageRating,
        int ratingCount,
        int encounterCount) {

    public ArticleSummary {
        if (averageRating == null) {
            throw new ValidationException("Average rating is required.");
        }
        if (ratingCount < 0) {
            throw new ValidationException("Rating count cannot be negative.");
        }
        if (ratingCount == 0 && averageRating.isPresent()) {
            throw new ValidationException("An unrated article cannot have an average rating.");
        }
        if (ratingCount > 0 && averageRating.isEmpty()) {
            throw new ValidationException("A rated article requires an average rating.");
        }
    }
}
