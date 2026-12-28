package com.devconnect.service;

import com.devconnect.domain.Article;
import com.devconnect.domain.User;
import com.devconnect.domain.Verification;
import com.devconnect.domain.VerificationStatus;
import com.devconnect.dto.ReviewQueueItem;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.ArticleRepository;
import com.devconnect.repository.TransactionManager;
import com.devconnect.repository.VerificationRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * Loads the reviewer queue and records verification decisions.
 * A status change inserts a verification row and updates the article status in one transaction.
 */
public final class VerificationService {

    static final String SELF_VERIFICATION_REFUSED = "You cannot verify your own article";
    static final String NOTE_REQUIRED = "A note is required";
    static final String STATUS_REQUIRED = "Verification status is required.";

    private final AccessPolicy accessPolicy;
    private final ArticleRepository articles;
    private final VerificationRepository verifications;
    private final TransactionManager transactionManager;
    private final Clock clock;

    public VerificationService(
            AccessPolicy accessPolicy,
            ArticleRepository articles,
            VerificationRepository verifications,
            TransactionManager transactionManager,
            Clock clock) {
        this.accessPolicy = Objects.requireNonNull(accessPolicy, "accessPolicy");
        this.articles = Objects.requireNonNull(articles, "articles");
        this.verifications = Objects.requireNonNull(verifications, "verifications");
        this.transactionManager = Objects.requireNonNull(transactionManager, "transactionManager");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public List<ReviewQueueItem> getUnverifiedQueue(User actor) {
        accessPolicy.requireReviewer(actor);
        return articles.findUnverified(actor.id());
    }

    public Verification setStatus(User actor, int articleId, VerificationStatus status, String note) {
        accessPolicy.requireReviewer(actor);
        VerificationStatus requiredStatus = requireStatus(status);
        Article current = articles.findById(articleId)
                .orElseThrow(() -> new NotFoundException("Article " + articleId + " was not found."));
        if (!current.canBeVerifiedBy(actor)) {
            throw new AuthorizationException(SELF_VERIFICATION_REFUSED);
        }
        String trimmedNote = requireNote(note);
        return transactionManager.inTransaction(
                () -> persistDecision(actor, articleId, requiredStatus, trimmedNote));
    }

    private Verification persistDecision(
            User reviewer, int articleId, VerificationStatus status, String note) {
        LocalDateTime reviewedAt = LocalDateTime.now(clock);
        Verification saved = verifications.insert(
                new Verification(0, articleId, status, reviewer, note, reviewedAt));
        articles.updateVerificationStatus(articleId, status);
        return saved;
    }

    private static VerificationStatus requireStatus(VerificationStatus status) {
        if (status == null) {
            throw new ValidationException(STATUS_REQUIRED);
        }
        return status;
    }

    private static String requireNote(String note) {
        if (note == null || note.isBlank()) {
            throw new ValidationException(NOTE_REQUIRED);
        }
        return note.trim();
    }
}
