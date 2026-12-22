package com.devconnect.domain;

import com.devconnect.exception.ValidationException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * One written fix for an article. Title and explanation are required; snippets are optional.
 */
public final class Solution {

    private final int id;
    private final String title;
    private final String explanation;
    private final User createdBy;
    private final LocalDateTime createdAt;
    private final List<CodeSnippet> snippets;

    public Solution(
            int id,
            String title,
            String explanation,
            User createdBy,
            LocalDateTime createdAt,
            List<CodeSnippet> snippets) {
        this.id = requireNonNegativeId(id);
        this.title = requireText(title, "Solution title is required.");
        this.explanation = requireText(explanation, "Solution explanation is required.");
        this.createdBy = requireCreatedBy(createdBy);
        this.createdAt = requireCreatedAt(createdAt);
        this.snippets = copySnippets(snippets);
    }

    public int id() {
        return id;
    }

    public String title() {
        return title;
    }

    public String explanation() {
        return explanation;
    }

    public User createdBy() {
        return createdBy;
    }

    public LocalDateTime createdAt() {
        return createdAt;
    }

    public List<CodeSnippet> snippets() {
        return snippets;
    }

    private static List<CodeSnippet> copySnippets(List<CodeSnippet> snippets) {
        if (snippets == null) {
            return List.of();
        }
        if (snippets.stream().anyMatch(Objects::isNull)) {
            throw new ValidationException("Solution snippets cannot contain a missing snippet.");
        }
        return List.copyOf(snippets);
    }

    private static User requireCreatedBy(User createdBy) {
        if (createdBy == null) {
            throw new ValidationException("Solution author is required.");
        }
        return createdBy;
    }

    private static LocalDateTime requireCreatedAt(LocalDateTime createdAt) {
        if (createdAt == null) {
            throw new ValidationException("Solution creation time is required.");
        }
        return createdAt;
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(message);
        }
        return value.trim();
    }

    private static int requireNonNegativeId(int id) {
        if (id < 0) {
            throw new ValidationException("Solution id cannot be negative.");
        }
        return id;
    }
}
