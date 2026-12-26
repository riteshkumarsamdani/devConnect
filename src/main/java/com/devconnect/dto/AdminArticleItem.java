package com.devconnect.dto;

import com.devconnect.domain.VerificationStatus;

/**
 * Administration row for any article. Carries display values only.
 */
public record AdminArticleItem(
        int id,
        String title,
        String technology,
        VerificationStatus status,
        String authorName,
        int version) {
}
