package com.devconnect.domain;

import com.devconnect.exception.ValidationException;
import java.time.LocalDateTime;

/**
 * Immutable history row for one earlier article revision.
 * {@code articleId} represents the Article association from the class diagram.
 */
public record ArticleVersion(
        int id,
        int articleId,
        int versionNumber,
        String snapshot,
        String changeNote,
        User editor,
        LocalDateTime savedAt) {

    public ArticleVersion {
        if (id < 0) {
            throw new ValidationException("Article version id cannot be negative.");
        }
        if (articleId < 0) {
            throw new ValidationException("Article id cannot be negative.");
        }
        if (versionNumber < 1) {
            throw new ValidationException("Version number must be at least 1.");
        }
        snapshot = requireText(snapshot, "Version snapshot is required.");
        changeNote = requireText(changeNote, "Change note is required.");
        if (editor == null) {
            throw new ValidationException("Version editor is required.");
        }
        if (savedAt == null) {
            throw new ValidationException("Version save time is required.");
        }
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(message);
        }
        return value.trim();
    }
}
