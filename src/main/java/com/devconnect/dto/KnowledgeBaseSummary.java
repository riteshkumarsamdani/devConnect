package com.devconnect.dto;

import com.devconnect.exception.ValidationException;
import java.util.List;

/**
 * Knowledge-base totals, category coverage, and the most frequently encountered articles.
 */
public record KnowledgeBaseSummary(
        int totalArticles,
        int verifiedCount,
        int unverifiedCount,
        List<CategoryCount> countsByCategory,
        List<TopEncounteredArticle> topEncountered) {

    public KnowledgeBaseSummary {
        if (totalArticles < 0) {
            throw new ValidationException("Total articles cannot be negative.");
        }
        if (verifiedCount < 0) {
            throw new ValidationException("Verified count cannot be negative.");
        }
        if (unverifiedCount < 0) {
            throw new ValidationException("Unverified count cannot be negative.");
        }
        countsByCategory = List.copyOf(countsByCategory);
        topEncountered = List.copyOf(topEncountered);
    }

    /**
     * Article count for one technology category, including zero when the category has no articles.
     */
    public record CategoryCount(String technology, int articleCount) {

        public CategoryCount {
            technology = requireText(technology, "Technology is required.");
            if (articleCount < 0) {
                throw new ValidationException("Article count cannot be negative.");
            }
        }
    }

    /**
     * One frequently encountered article in the knowledge-base summary.
     */
    public record TopEncounteredArticle(int id, String title, String technology, int encounterCount) {

        public TopEncounteredArticle {
            if (id <= 0) {
                throw new ValidationException("Article id must be positive.");
            }
            title = requireText(title, "Article title is required.");
            technology = requireText(technology, "Technology is required.");
            if (encounterCount < 1) {
                throw new ValidationException("Encounter count must be at least 1.");
            }
        }
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(message);
        }
        return value.trim();
    }
}
