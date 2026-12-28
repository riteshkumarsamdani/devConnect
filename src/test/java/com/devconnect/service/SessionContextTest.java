package com.devconnect.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.exception.ValidationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SessionContextTest {

    private SessionContext session;
    private User signedInUser;

    @BeforeEach
    void setUp() {
        session = new SessionContext();
        signedInUser = new User(
                1, "Ada Lovelace", "ada", "ada@devconnect.local", "stored-hash", Role.REVIEWER, true);
    }

    @Test
    void newSessionIsSignedOut() {
        assertFalse(session.isSignedIn());
        assertTrue(session.getCurrentUser().isEmpty());
    }

    @Test
    void loginEstablishesTheSession() {
        session.login(signedInUser);

        assertTrue(session.isSignedIn());
    }

    @Test
    void currentUserIsAvailableAfterLogin() {
        session.login(signedInUser);

        assertEquals(signedInUser, session.getCurrentUser().orElseThrow());
        assertEquals("ada", session.getCurrentUser().orElseThrow().username());
    }

    @Test
    void currentUserRoleIsRetained() {
        session.login(signedInUser);

        assertEquals(Role.REVIEWER, session.getCurrentUser().orElseThrow().role());
    }

    @Test
    void logoutClearsTheSession() {
        session.login(signedInUser);

        session.logout();

        assertTrue(session.getCurrentUser().isEmpty());
    }

    @Test
    void isSignedInBecomesFalseAfterLogout() {
        session.login(signedInUser);

        session.logout();

        assertFalse(session.isSignedIn());
    }

    @Test
    void nullUserCannotEstablishASession() {
        ValidationException exception = assertThrows(ValidationException.class, () -> session.login(null));

        assertEquals("User is required.", exception.getMessage());
        assertFalse(session.isSignedIn());
        assertTrue(session.getCurrentUser().isEmpty());
    }
}
