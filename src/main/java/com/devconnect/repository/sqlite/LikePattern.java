package com.devconnect.repository.sqlite;

import com.devconnect.exception.ValidationException;
import java.util.Locale;

/**
 * Builds a case-insensitive SQL LIKE pattern that matches a keyword as literal text.
 */
public final class LikePattern {

    private static final String KEYWORD_REQUIRED = "Search keyword is required.";

    private LikePattern() {
    }

    public static String contains(String keyword) {
        String required = requireKeyword(keyword);
        String escaped = escapeLikeMetacharacters(required.trim().toLowerCase(Locale.ROOT));
        return "%" + escaped + "%";
    }

    private static String requireKeyword(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            throw new ValidationException(KEYWORD_REQUIRED);
        }
        return keyword;
    }

    private static String escapeLikeMetacharacters(String keyword) {
        return keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
