package com.devconnect.cli;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.repository.memory.InMemoryUserRepository;
import com.devconnect.service.AuthService;
import com.devconnect.service.PasswordHasher;
import com.devconnect.service.SessionContext;
import org.junit.jupiter.api.Test;

class SignedInMenuTest {

    @Test
    void showDisplaysTheRoleMenuAndSignOutOption() {
        SessionContext session = new SessionContext();
        User reviewer = signedInUser(Role.REVIEWER);
        session.login(reviewer);
        ScriptedConsoleIO console = new ScriptedConsoleIO("1");
        SignedInMenu menu = new SignedInMenu(console, authService(session), reviewer);

        menu.show();

        String printed = console.capturedOutput();
        assertTrue(printed.contains(SignedInMenu.REVIEWER_TITLE));
        assertTrue(printed.contains("1. " + SignedInMenu.SIGN_OUT_LABEL));
        assertFalse(session.isSignedIn());
    }

    private static AuthService authService(SessionContext session) {
        return new AuthService(new InMemoryUserRepository(), new UnusedPasswordHasher(), session);
    }

    private static User signedInUser(Role role) {
        return new User(1, "Rita Reviewer", "rita", "rita@devconnect.local", "stored-hash", role, true);
    }

    private static final class UnusedPasswordHasher implements PasswordHasher {

        @Override
        public String hash(char[] password) {
            return "hashed-password-value";
        }

        @Override
        public boolean matches(char[] password, String encodedHash) {
            return false;
        }
    }
}
