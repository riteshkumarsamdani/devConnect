package com.devconnect.service;

import com.devconnect.domain.User;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.ValidationException;

/**
 * Central authorization rules for authoring, review, administration, and shared reviewer/admin work.
 * ADMIN is administration-only and does not inherit developer or reviewer permissions.
 */
public final class AccessPolicy {

    static final String USER_REQUIRED = "User is required.";
    static final String ACCOUNT_INACTIVE = "This account is deactivated.";
    static final String AUTHOR_PERMISSION_REQUIRED = "Developer or reviewer permission is required.";
    static final String REVIEWER_PERMISSION_REQUIRED = "Reviewer permission is required.";
    static final String ADMIN_PERMISSION_REQUIRED = "Admin permission is required.";
    static final String REVIEWER_OR_ADMIN_PERMISSION_REQUIRED = "Reviewer or admin permission is required.";

    public void requireAuthor(User user) {
        User actor = requireUser(user);
        if (!actor.canAuthor()) {
            throw new AuthorizationException(AUTHOR_PERMISSION_REQUIRED);
        }
    }

    public void requireReviewer(User user) {
        User actor = requireUser(user);
        if (!actor.isReviewer()) {
            throw new AuthorizationException(REVIEWER_PERMISSION_REQUIRED);
        }
    }

    public void requireAdmin(User user) {
        User actor = requireUser(user);
        if (!actor.isAdmin()) {
            throw new AuthorizationException(ADMIN_PERMISSION_REQUIRED);
        }
    }

    public void requireReviewerOrAdmin(User user) {
        User actor = requireUser(user);
        if (!actor.isReviewer() && !actor.isAdmin()) {
            throw new AuthorizationException(REVIEWER_OR_ADMIN_PERMISSION_REQUIRED);
        }
    }

    private static User requireUser(User user) {
        if (user == null) {
            throw new ValidationException(USER_REQUIRED);
        }
        if (!user.active()) {
            throw new AuthorizationException(ACCOUNT_INACTIVE);
        }
        return user;
    }
}
