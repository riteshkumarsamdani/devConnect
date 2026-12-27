package com.devconnect.domain;

import com.devconnect.exception.ValidationException;
import java.time.LocalDateTime;

/**
 * One user's usefulness score for an article. Scores must stay between 1 and 5.
 * {@code articleId} represents the Article association from the class diagram.
 */
public final class Rating {

    public static final int MIN_SCORE = 1;
    public static final int MAX_SCORE = 5;

    private final int id;
    private final int articleId;
    private final User user;
    private int score;
    private final LocalDateTime updatedAt;

    public Rating(int id, int articleId, User user, int score, LocalDateTime updatedAt) {
        this.id = requireNonNegativeId(id, "Rating id cannot be negative.");
        this.articleId = requireNonNegativeId(articleId, "Article id cannot be negative.");
        this.user = requireUser(user);
        this.score = requireScore(score);
        this.updatedAt = requireUpdatedAt(updatedAt);
    }

    public int id() {
        return id;
    }

    public int articleId() {
        return articleId;
    }

    public User user() {
        return user;
    }

    public int score() {
        return score;
    }

    public LocalDateTime updatedAt() {
        return updatedAt;
    }

    public void updateScore(int newScore) {
        this.score = requireScore(newScore);
    }

    private static int requireScore(int score) {
        if (score < MIN_SCORE || score > MAX_SCORE) {
            throw new ValidationException("Rating score must be between 1 and 5.");
        }
        return score;
    }

    private static User requireUser(User user) {
        if (user == null) {
            throw new ValidationException("Rating user is required.");
        }
        return user;
    }

    private static LocalDateTime requireUpdatedAt(LocalDateTime updatedAt) {
        if (updatedAt == null) {
            throw new ValidationException("Rating update time is required.");
        }
        return updatedAt;
    }

    private static int requireNonNegativeId(int id, String message) {
        if (id < 0) {
            throw new ValidationException(message);
        }
        return id;
    }
}
