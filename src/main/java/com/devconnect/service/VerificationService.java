package com.devconnect.service;

import com.devconnect.domain.User;
import com.devconnect.dto.ReviewQueueItem;
import com.devconnect.repository.ArticleRepository;
import java.util.List;
import java.util.Objects;

/**
 * Authorizes review work. The unverified queue is visible only to reviewers.
 */
public final class VerificationService {

    private final AccessPolicy accessPolicy;
    private final ArticleRepository articles;

    public VerificationService(AccessPolicy accessPolicy, ArticleRepository articles) {
        this.accessPolicy = Objects.requireNonNull(accessPolicy, "accessPolicy");
        this.articles = Objects.requireNonNull(articles, "articles");
    }

    public List<ReviewQueueItem> getUnverifiedQueue(User actor) {
        accessPolicy.requireReviewer(actor);
        return articles.findUnverified();
    }
}
