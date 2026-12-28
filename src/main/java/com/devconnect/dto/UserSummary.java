package com.devconnect.dto;

import com.devconnect.domain.Role;

/**
 * Admin user-list row. Carries display values only.
 */
public record UserSummary(
        int id,
        String fullName,
        String username,
        String email,
        Role role,
        boolean active) {
}
