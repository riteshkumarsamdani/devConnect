package com.devconnect.dto;

import com.devconnect.exception.ValidationException;
import java.util.Optional;

/**
 * Aggregate rating view for one article. Average is absent when the article has no ratings.
 */
public record RatingSummary(Optional<Double> averageScore, int ratingCount) {

    public RatingSummary {
        if (averageScore == null) {
            throw new ValidationException("Average score is required.");
        }
        if (ratingCount < 0) {
            throw new ValidationException("Rating count cannot be negative.");
        }
        if (ratingCount == 0 && averageScore.isPresent()) {
            throw new ValidationException("An unrated article cannot have an average score.");
        }
        if (ratingCount > 0 && averageScore.isEmpty()) {
            throw new ValidationException("A rated article requires an average score.");
        }
    }

    public static RatingSummary none() {
        return new RatingSummary(Optional.empty(), 0);
    }
}
