package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AccessPolicyTest {

    private AccessPolicy accessPolicy;
    private User developer;
    private User reviewer;
    private User admin;

    @BeforeEach
    void setUp() {
        accessPolicy = new AccessPolicy();
        developer = user(1, "alice", Role.DEVELOPER);
        reviewer = user(2, "rita", Role.REVIEWER);
        admin = user(3, "ada", Role.ADMIN);
    }

    @Test
    void developerPassesRequireAuthor() {
        assertDoesNotThrow(() -> accessPolicy.requireAuthor(developer));
    }

    @Test
    void reviewerPassesRequireAuthor() {
        assertDoesNotThrow(() -> accessPolicy.requireAuthor(reviewer));
    }

    @Test
    void adminFailsRequireAuthor() {
        AuthorizationException exception =
                assertThrows(AuthorizationException.class, () -> accessPolicy.requireAuthor(admin));

        assertEquals(AccessPolicy.AUTHOR_PERMISSION_REQUIRED, exception.getMessage());
    }

    @Test
    void reviewerPassesRequireReviewer() {
        assertDoesNotThrow(() -> accessPolicy.requireReviewer(reviewer));
    }

    @Test
    void developerFailsRequireReviewer() {
        AuthorizationException exception =
                assertThrows(AuthorizationException.class, () -> accessPolicy.requireReviewer(developer));

        assertEquals(AccessPolicy.REVIEWER_PERMISSION_REQUIRED, exception.getMessage());
    }

    @Test
    void adminFailsRequireReviewer() {
        AuthorizationException exception =
                assertThrows(AuthorizationException.class, () -> accessPolicy.requireReviewer(admin));

        assertEquals(AccessPolicy.REVIEWER_PERMISSION_REQUIRED, exception.getMessage());
    }

    @Test
    void adminPassesRequireAdmin() {
        assertDoesNotThrow(() -> accessPolicy.requireAdmin(admin));
    }

    @Test
    void developerFailsRequireAdmin() {
        AuthorizationException exception =
                assertThrows(AuthorizationException.class, () -> accessPolicy.requireAdmin(developer));

        assertEquals(AccessPolicy.ADMIN_PERMISSION_REQUIRED, exception.getMessage());
    }

    @Test
    void reviewerFailsRequireAdmin() {
        AuthorizationException exception =
                assertThrows(AuthorizationException.class, () -> accessPolicy.requireAdmin(reviewer));

        assertEquals(AccessPolicy.ADMIN_PERMISSION_REQUIRED, exception.getMessage());
    }

    @Test
    void reviewerPassesRequireReviewerOrAdmin() {
        assertDoesNotThrow(() -> accessPolicy.requireReviewerOrAdmin(reviewer));
    }

    @Test
    void adminPassesRequireReviewerOrAdmin() {
        assertDoesNotThrow(() -> accessPolicy.requireReviewerOrAdmin(admin));
    }

    @Test
    void developerFailsRequireReviewerOrAdmin() {
        AuthorizationException exception =
                assertThrows(AuthorizationException.class, () -> accessPolicy.requireReviewerOrAdmin(developer));

        assertEquals(AccessPolicy.REVIEWER_OR_ADMIN_PERMISSION_REQUIRED, exception.getMessage());
    }

    @Test
    void inactiveUserIsRejectedByRequireAuthor() {
        User inactive = new User(
                1,
                "alice Example",
                "alice",
                "alice@devconnect.local",
                "stored-hash",
                Role.DEVELOPER,
                false);

        AuthorizationException exception =
                assertThrows(AuthorizationException.class, () -> accessPolicy.requireAuthor(inactive));

        assertEquals(AccessPolicy.ACCOUNT_INACTIVE, exception.getMessage());
    }

    @Test
    void nullUserIsRejectedByRequireAuthor() {
        ValidationException exception =
                assertThrows(ValidationException.class, () -> accessPolicy.requireAuthor(null));

        assertEquals(AccessPolicy.USER_REQUIRED, exception.getMessage());
    }

    @Test
    void nullUserIsRejectedByRequireReviewer() {
        ValidationException exception =
                assertThrows(ValidationException.class, () -> accessPolicy.requireReviewer(null));

        assertEquals(AccessPolicy.USER_REQUIRED, exception.getMessage());
    }

    @Test
    void nullUserIsRejectedByRequireAdmin() {
        ValidationException exception =
                assertThrows(ValidationException.class, () -> accessPolicy.requireAdmin(null));

        assertEquals(AccessPolicy.USER_REQUIRED, exception.getMessage());
    }

    @Test
    void nullUserIsRejectedByRequireReviewerOrAdmin() {
        ValidationException exception =
                assertThrows(ValidationException.class, () -> accessPolicy.requireReviewerOrAdmin(null));

        assertEquals(AccessPolicy.USER_REQUIRED, exception.getMessage());
    }

    private static User user(int id, String username, Role role) {
        return new User(
                id,
                username + " Example",
                username,
                username + "@devconnect.local",
                "stored-hash",
                role,
                true);
    }
}
