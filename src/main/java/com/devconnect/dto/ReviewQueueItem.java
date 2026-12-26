package com.devconnect.dto;

import java.time.LocalDateTime;

/**
 * Review-queue row for an unverified article. Carries display values only.
 */
public record ReviewQueueItem(
        int id,
        String title,
        String technology,
        String authorName,
        int version,
        LocalDateTime updatedAt) {
}
