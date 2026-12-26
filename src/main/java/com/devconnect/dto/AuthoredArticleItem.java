package com.devconnect.dto;

import com.devconnect.domain.VerificationStatus;

/**
 * Author's own article row. Carries display values only.
 */
public record AuthoredArticleItem(
        int id,
        String title,
        String technology,
        VerificationStatus status,
        int version) {
}
