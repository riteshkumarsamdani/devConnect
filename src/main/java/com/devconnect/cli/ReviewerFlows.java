package com.devconnect.cli;

import java.util.Objects;

/**
 * Reviewer CLI collaborators passed into the reviewer menu.
 */
public record ReviewerFlows(
        ReviewQueueFlow reviewQueue,
        VerifyArticleFlow verifyArticle,
        CategoriesFlow categories,
        SummaryFlow summary) {

    public ReviewerFlows {
        Objects.requireNonNull(reviewQueue, "reviewQueue");
        Objects.requireNonNull(verifyArticle, "verifyArticle");
        Objects.requireNonNull(categories, "categories");
        Objects.requireNonNull(summary, "summary");
    }
}
