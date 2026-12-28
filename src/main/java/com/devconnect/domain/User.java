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

    public User(
            int id,
            String fullName,
            String username,
            String email,
            String passwordHash,
            Role role,
            boolean active) {
        this.id = requireNonNegativeId(id);
        this.fullName = requireText(fullName, "Full name is required.");
        this.username = requireText(username, "Username is required.");
        this.email = requireText(email, "Email is required.");
        this.passwordHash = requireText(passwordHash, "Password hash is required.");
        this.role = requireRole(role);
        this.active = active;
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

    public User withRole(Role newRole) {
        return new User(id, fullName, username, email, passwordHash, newRole, active);
    }

    public User withActive(boolean newActive) {
        return new User(id, fullName, username, email, passwordHash, role, newActive);
    }

    public User withPasswordHash(String newPasswordHash) {
        return new User(id, fullName, username, email, newPasswordHash, role, active);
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
}
