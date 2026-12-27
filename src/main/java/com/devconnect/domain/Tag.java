package com.devconnect.domain;

import com.devconnect.exception.ValidationException;
import java.util.Locale;

/**
 * Free-text article tag. The stored name keeps display spelling; {@link #normalize(String)} is the comparison key.
 */
public final class Tag {

    private final int id;
    private final String name;

    public Tag(int id, String name) {
        this.id = requireNonNegativeId(id);
        this.name = displayName(name);
    }

    public int id() {
        return id;
    }

    public String name() {
        return name;
    }

    /**
     * Trims, collapses internal whitespace, and folds case so equivalent tags share one key.
     */
    public static String normalize(String value) {
        return displayName(value).toLowerCase(Locale.ROOT);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Tag tag)) {
            return false;
        }
        if (id > 0 && tag.id > 0) {
            return id == tag.id;
        }
        return normalize(name).equals(normalize(tag.name));
    }

    @Override
    public int hashCode() {
        if (id > 0) {
            return Integer.hashCode(id);
        }
        return normalize(name).hashCode();
    }

    @Override
    public String toString() {
        return "Tag[id=" + id + ", name=" + name + "]";
    }

    private static String displayName(String value) {
        if (value == null || value.isBlank()) {
            throw new ValidationException("Tag name is required.");
        }
        return value.trim().replaceAll("\\s+", " ");
    }

    private static int requireNonNegativeId(int id) {
        if (id < 0) {
            throw new ValidationException("Tag id cannot be negative.");
        }
        return id;
    }
}
