package com.devconnect.dto;

import com.devconnect.domain.VerificationStatus;

/**
 * Search input carrier. {@link #hasAnyCriterion()} reports whether any filter was supplied.
 */
public record SearchCriteria(
        String keyword,
        Integer categoryId,
        String tag,
        VerificationStatus status) {

    public boolean hasAnyCriterion() {
        return hasText(keyword) || categoryId != null || hasText(tag) || status != null;
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
