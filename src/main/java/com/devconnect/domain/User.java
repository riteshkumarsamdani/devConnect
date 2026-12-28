package com.devconnect.domain;

import com.devconnect.exception.ValidationException;
import java.util.Locale;

/**
 * Immutable account identity used by article authorship, review, and rating rules.
 * Password hashes are held for later authentication stories and are omitted from {@link #toString()}.
 *
 * <p>Identity policy: two persisted users ({@code id > 0}) are the same when their ids match;
 * two unsaved users ({@code id == 0}) are the same when their usernames match ignoring case;
 * a persisted user and an unsaved user are never the same identity. Mixed equality would break
 * transitivity once persisted users are identified by id.
 */
public final class User {

    private final int id;
    private final String fullName;
    private final String username;
    private final String email;
    private final String passwordHash;
    private final Role role;
    private final boolean active;
    private final boolean displayOnly;

    public User(
            int id,
            String fullName,
            String username,
            String email,
            String passwordHash,
            Role role,
            boolean active) {
        this(
                id,
                fullName,
                username,
                email,
                requireText(passwordHash, "Password hash is required."),
                role,
                active,
                false);
    }

    /**
     * Builds a user loaded for display. The account may be deactivated.
     * {@link #passwordHash()} is unavailable on the returned instance.
     */
    public static User forDisplay(
            int id, String fullName, String username, String email, Role role, boolean active) {
        return new User(id, fullName, username, email, null, role, active, true);
    }

    private User(
            int id,
            String fullName,
            String username,
            String email,
            String passwordHash,
            Role role,
            boolean active,
            boolean displayOnly) {
        this.id = requireNonNegativeId(id);
        this.fullName = requireText(fullName, "Full name is required.");
        this.username = requireText(username, "Username is required.");
        this.email = requireText(email, "Email is required.");
        this.passwordHash = requirePasswordHash(passwordHash, displayOnly);
        this.role = requireRole(role);
        this.active = active;
        this.displayOnly = displayOnly;
    }

    public int id() {
        return id;
    }

    public String fullName() {
        return fullName;
    }

    public String username() {
        return username;
    }

    public String email() {
        return email;
    }

    public String passwordHash() {
        if (displayOnly) {
            throw new IllegalStateException("Password hash is not available for a display user.");
        }
        return passwordHash;
    }

    public Role role() {
        return role;
    }

    public boolean active() {
        return active;
    }

    public boolean isReviewer() {
        return role == Role.REVIEWER;
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    public boolean canAuthor() {
        return role.includes(Role.DEVELOPER);
    }

    /**
     * Returns a display copy of this user. Display instances are returned unchanged.
     */
    public User toDisplayUser() {
        if (displayOnly) {
            return this;
        }
        return forDisplay(id, fullName, username, email, role, active);
    }

    public User withRole(Role newRole) {
        return new User(id, fullName, username, email, passwordHash, newRole, active, displayOnly);
    }

    public User withActive(boolean newActive) {
        return new User(id, fullName, username, email, passwordHash, role, newActive, displayOnly);
    }

    public boolean sameIdentityAs(User other) {
        if (other == null) {
            return false;
        }
        if (isPersisted() && other.isPersisted()) {
            return id == other.id;
        }
        if (!isPersisted() && !other.isPersisted()) {
            return normalizedUsername().equals(other.normalizedUsername());
        }
        return false;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof User user)) {
            return false;
        }
        return sameIdentityAs(user);
    }

    @Override
    public int hashCode() {
        if (isPersisted()) {
            return Integer.hashCode(id);
        }
        return normalizedUsername().hashCode();
    }

    @Override
    public String toString() {
        return "User[id=" + id
                + ", username=" + username
                + ", role=" + role
                + ", active=" + active
                + "]";
    }

    private boolean isPersisted() {
        return id > 0;
    }

    private String normalizedUsername() {
        return username.toLowerCase(Locale.ROOT);
    }

    private static int requireNonNegativeId(int id) {
        if (id < 0) {
            throw new ValidationException("User id cannot be negative.");
        }
        return id;
    }

    private static Role requireRole(Role role) {
        if (role == null) {
            throw new ValidationException("Role is required.");
        }
        return role;
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(message);
        }
        return value.trim();
    }

    private static String requirePasswordHash(String passwordHash, boolean displayOnly) {
        if (displayOnly) {
            if (passwordHash != null) {
                throw new IllegalArgumentException("A display user cannot hold a password hash.");
            }
            return null;
        }
        return requireText(passwordHash, "Password hash is required.");
    }
}
