package com.devconnect.dto;

import com.devconnect.domain.Article;
import com.devconnect.domain.ArticleVersion;
import com.devconnect.domain.Verification;
import com.devconnect.exception.ValidationException;
import java.util.List;
import java.util.Optional;

/**
 * Read model for opening one article. The rating summary and encounter count are included.
 */
public record ArticleDetails(
        Article article,
        String authorName,
        List<String> contributorNames,
        Optional<Verification> latestVerification,
        List<ArticleVersion> versions,
        RatingSummary ratingSummary,
        int encounterCount) {

    public ArticleDetails {
        article = requireArticle(article);
        authorName = requireAuthorName(authorName);
        contributorNames = copyContributorNames(contributorNames);
        latestVerification = requireLatestVerification(latestVerification);
        versions = copyVersions(versions);
        ratingSummary = requireRatingSummary(ratingSummary);
        if (encounterCount < 0) {
            throw new ValidationException("Encounter count cannot be negative.");
        }
    }

    private static Article requireArticle(Article article) {
        if (article == null) {
            throw new ValidationException("Article is required.");
        }
        return article;
    }

    private static String requireAuthorName(String authorName) {
        if (authorName == null || authorName.isBlank()) {
            throw new ValidationException("Author name is required.");
        }
        return authorName.trim();
    }

    private static List<String> copyContributorNames(List<String> contributorNames) {
        if (contributorNames == null) {
            throw new ValidationException("Contributor names are required.");
        }
        for (String contributorName : contributorNames) {
            if (contributorName == null || contributorName.isBlank()) {
                throw new ValidationException("Contributor names cannot contain a missing name.");
            }
        }
        return List.copyOf(contributorNames);
    }

    private static Optional<Verification> requireLatestVerification(Optional<Verification> latestVerification) {
        if (latestVerification == null) {
            throw new ValidationException("Latest verification is required.");
        }
        return latestVerification;
    }

    private static List<ArticleVersion> copyVersions(List<ArticleVersion> versions) {
        if (versions == null) {
            throw new ValidationException("Article versions are required.");
        }
        if (versions.stream().anyMatch(version -> version == null)) {
            throw new ValidationException("Article versions cannot contain a missing version.");
        }
        return List.copyOf(versions);
    }

    private static RatingSummary requireRatingSummary(RatingSummary ratingSummary) {
        if (ratingSummary == null) {
            throw new ValidationException("Rating summary is required.");
        }
        return ratingSummary;
    }
}
