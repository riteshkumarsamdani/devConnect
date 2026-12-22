package com.devconnect.domain;

import com.devconnect.exception.ValidationException;

/**
 * Application roles. REVIEWER includes every DEVELOPER permission.
 * ADMIN is administration-only and does not inherit article permissions.
 */
public enum Role {
    DEVELOPER,
    REVIEWER,
    ADMIN;

    /**
     * Returns whether this role grants the permissions of {@code required}.
     * A role always includes itself. REVIEWER includes DEVELOPER. ADMIN includes only ADMIN.
     */
    public boolean includes(Role required) {
        if (required == null) {
            throw new ValidationException("Role is required.");
        }
        if (this == required) {
            return true;
        }
        return this == REVIEWER && required == DEVELOPER;
    }
}
