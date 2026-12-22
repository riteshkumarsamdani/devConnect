package com.devconnect.dto;

import com.devconnect.domain.VerificationStatus;

/**
 * Search and list row for an article. Carries display values only.
 */
public record ArticleSummary(
        int id,
        String title,
        String technology,
        VerificationStatus status,
        Double averageRating,
        int ratingCount,
        int encounterCount) {
}
