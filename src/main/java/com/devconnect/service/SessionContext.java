package com.devconnect.service;

import com.devconnect.domain.User;
import com.devconnect.exception.ValidationException;
import java.util.Optional;

/**
 * In-memory record of the currently signed-in user. Authentication decisions belong in {@link AuthService}.
 */
public final class SessionContext {

    private User currentUser;

    /**
     * Establishes the session for {@code user}. A previously signed-in user is replaced.
     */
    public void login(User user) {
        this.currentUser = requireUser(user);
    }

    /**
     * Clears the current user. Calling logout on an already signed-out session is a no-op.
     */
    public void logout() {
        this.currentUser = null;
    }

    public Optional<User> getCurrentUser() {
        return Optional.ofNullable(currentUser);
    }

    public boolean isSignedIn() {
        return currentUser != null;
    }

    private static User requireUser(User user) {
        if (user == null) {
            throw new ValidationException("User is required.");
        }
        return user;
    }
}
