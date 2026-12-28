package com.devconnect.domain;

import com.devconnect.exception.ValidationException;
import java.util.Locale;

/**
 * Technology category. Display spelling is kept separately from the comparison key.
 */
public final class Category {

    private final int id;
    private final String name;

    public Category(int id, String name) {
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
     * Returns a case-folded comparison key after trimming and collapsing internal whitespace.
     */
    public static String normalizeName(String value) {
        return displayName(value).toLowerCase(Locale.ROOT);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Category category)) {
            return false;
        }
        if (id > 0 && category.id > 0) {
            return id == category.id;
        }
        return normalizeName(name).equals(normalizeName(category.name));
    }

    @Override
    public int hashCode() {
        if (id > 0) {
            return Integer.hashCode(id);
        }
        return normalizeName(name).hashCode();
    }

    @Override
    public String toString() {
        return "Category[id=" + id + ", name=" + name + "]";
    }

    private static String displayName(String value) {
        if (value == null || value.isBlank()) {
            throw new ValidationException("Category name is required.");
        }
        return value.trim().replaceAll("\\s+", " ");
    }

    private static int requireNonNegativeId(int id) {
        if (id < 0) {
            throw new ValidationException("Category id cannot be negative.");
        }
        return id;
    }
}
