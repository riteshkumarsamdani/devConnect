package com.devconnect.service;

import com.devconnect.domain.Role;
import com.devconnect.domain.User;
import com.devconnect.dto.RegistrationRequest;
import com.devconnect.exception.AuthenticationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.DuplicateException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.repository.UserRepository;
import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;

/**
 * Registers developer accounts and authenticates sign-in against stored password hashes.
 */
public final class AuthService {

    static final String USERNAME_ALREADY_TAKEN = "Username already taken";
    static final String EMAIL_ALREADY_REGISTERED = "Email already registered";
    static final String INVALID_CREDENTIALS = "Invalid username or password";
    static final String ACCOUNT_DEACTIVATED = "This account is deactivated. Contact an administrator.";
    static final String CURRENT_PASSWORD_INCORRECT = "Current password is incorrect.";
    static final String NEW_PASSWORD_MUST_DIFFER = "New password must be different from the current password.";
    private static final String USER_REQUIRED = "User is required.";
    private static final String FULL_NAME_REQUIRED = "Full name is required.";
    private static final String USERNAME_REQUIRED = "Username is required.";
    private static final String EMAIL_REQUIRED = "Email is required.";
    private static final String INVALID_EMAIL_ADDRESS = "Please enter a valid email address.";
    private static final String PASSWORD_REQUIRED = "Password is required.";

    private final UserRepository users;
    private final PasswordHasher passwordHasher;
    private final SessionContext session;

    public AuthService(UserRepository users, PasswordHasher passwordHasher, SessionContext session) {
        this.users = Objects.requireNonNull(users, "users");
        this.passwordHasher = Objects.requireNonNull(passwordHasher, "passwordHasher");
        this.session = Objects.requireNonNull(session, "session");
    }

    /**
     * Creates an active {@link Role#DEVELOPER} account from {@code request}.
     * The request password is cleared before this method returns.
     */
    public User register(RegistrationRequest request) {
        RegistrationRequest incoming = Objects.requireNonNull(request, "request");
        try {
            return registerValidated(incoming);
        } finally {
            incoming.clearPassword();
        }
    }

    /**
     * Verifies credentials and, for an active account, establishes the session.
     * Unknown usernames and wrong passwords share {@link #INVALID_CREDENTIALS}.
     * The caller retains ownership of {@code password}.
     */
    public User login(String username, char[] password) {
        String usernameValue = requireText(username, USERNAME_REQUIRED);
        requirePassword(password);
        User authenticated = authenticate(usernameValue, password);
        requireActiveAccount(authenticated);
        User displayUser = authenticated.toDisplayUser();
        session.login(displayUser);
        return displayUser;
    }

    public void logout() {
        session.logout();
    }

    /**
     * Replaces the signed-in user's password after verifying the current password.
     * The session stays signed in. Both password arrays are cleared before this method returns.
     */
    public void changePassword(User actor, char[] currentPassword, char[] newPassword) {
        try {
            User signedIn = requireActor(actor);
            requirePassword(currentPassword);
            requirePassword(newPassword);
            User stored = users.findById(signedIn.id())
                    .orElseThrow(() -> new NotFoundException("User " + signedIn.id() + " was not found."));
            requireActiveAccount(stored);
            if (!passwordHasher.matches(currentPassword, stored.passwordHash())) {
                throw new ValidationException(CURRENT_PASSWORD_INCORRECT);
            }
            if (Arrays.equals(currentPassword, newPassword)) {
                throw new ValidationException(NEW_PASSWORD_MUST_DIFFER);
            }
            users.updatePasswordHash(stored.id(), passwordHasher.hash(newPassword));
            User reloaded = users.findById(stored.id())
                    .orElseThrow(() -> new NotFoundException("User " + stored.id() + " was not found."));
            if (session.getCurrentUser().filter(user -> user.id() == stored.id()).isPresent()) {
                session.login(reloaded.toDisplayUser());
            }
        } finally {
            wipe(currentPassword);
            wipe(newPassword);
        }
    }

    /**
     * Rejects a blank registration full name. The same rule is applied by {@link #register}.
     */
    public void validateFullName(String fullName) {
        requireText(fullName, FULL_NAME_REQUIRED);
    }

    /**
     * Rejects a blank or already-taken registration username, ignoring case.
     */
    public void validateUsernameForRegistration(String username) {
        rejectTakenUsername(requireText(username, USERNAME_REQUIRED));
    }

    /**
     * Rejects a blank, malformed, or already-registered email, ignoring case.
     */
    public void validateEmailForRegistration(String email) {
        rejectTakenEmail(requireRegistrationEmail(email));
    }

    /**
     * Rejects a missing or blank registration password. The password value is never included in the error.
     */
    public void validatePassword(char[] password) {
        requirePassword(password);
    }

    private User registerValidated(RegistrationRequest request) {
        String fullName = requireText(request.fullName(), FULL_NAME_REQUIRED);
        String username = requireText(request.username(), USERNAME_REQUIRED);
        String email = requireRegistrationEmail(request.email());
        char[] password = request.password();
        try {
            requirePassword(password);
            rejectTakenUsername(username);
            rejectTakenEmail(email);
            String passwordHash = passwordHasher.hash(password);
            User unsavedUser = new User(0, fullName, username, email, passwordHash, Role.DEVELOPER, true);
            return saveNewUser(unsavedUser, username, email);
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    private User authenticate(String username, char[] password) {
        Optional<User> found = users.findByUsername(username);
        if (found.isEmpty()) {
            throw new AuthenticationException(INVALID_CREDENTIALS);
        }
        User user = found.get();
        if (!passwordHasher.matches(password, user.passwordHash())) {
            throw new AuthenticationException(INVALID_CREDENTIALS);
        }
        return user;
    }

    private static void requireActiveAccount(User user) {
        if (!user.active()) {
            throw new AuthenticationException(ACCOUNT_DEACTIVATED);
        }
    }

    private User saveNewUser(User unsavedUser, String username, String email) {
        try {
            return users.save(unsavedUser);
        } catch (DuplicateException | DataAccessException persistenceConflict) {
            throw translatedConflictOrOriginal(persistenceConflict, username, email);
        }
    }

    private RuntimeException translatedConflictOrOriginal(
            RuntimeException persistenceConflict, String username, String email) {
        try {
            if (users.existsByUsername(username)) {
                return new DuplicateException(USERNAME_ALREADY_TAKEN, persistenceConflict);
            }
            if (users.existsByEmail(email)) {
                return new DuplicateException(EMAIL_ALREADY_REGISTERED, persistenceConflict);
            }
        } catch (DataAccessException lookupFailure) {
            persistenceConflict.addSuppressed(lookupFailure);
        }
        return persistenceConflict;
    }

    private void rejectTakenUsername(String username) {
        if (users.existsByUsername(username)) {
            throw new DuplicateException(USERNAME_ALREADY_TAKEN);
        }
    }

    private void rejectTakenEmail(String email) {
        if (users.existsByEmail(email)) {
            throw new DuplicateException(EMAIL_ALREADY_REGISTERED);
        }
    }

    static void requirePassword(char[] password) {
        if (isBlank(password)) {
            throw new ValidationException(PASSWORD_REQUIRED);
        }
    }

    private static User requireActor(User actor) {
        if (actor == null) {
            throw new ValidationException(USER_REQUIRED);
        }
        return actor;
    }

    private static void wipe(char[] password) {
        if (password != null) {
            Arrays.fill(password, '\0');
        }
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(message);
        }
        return value.trim();
    }

    private static String requireRegistrationEmail(String email) {
        String emailValue = requireText(email, EMAIL_REQUIRED);
        if (!isWellFormedEmail(emailValue)) {
            throw new ValidationException(INVALID_EMAIL_ADDRESS);
        }
        return emailValue;
    }

    private static boolean isWellFormedEmail(String email) {
        if (containsWhitespace(email)) {
            return false;
        }
        int atSign = email.indexOf('@');
        if (atSign <= 0 || atSign != email.lastIndexOf('@') || atSign == email.length() - 1) {
            return false;
        }
        return isWellFormedDomain(email.substring(atSign + 1));
    }

    private static boolean isWellFormedDomain(String domain) {
        return domain.indexOf('.') >= 0
                && !domain.startsWith(".")
                && !domain.endsWith(".")
                && !domain.contains("..");
    }

    private static boolean containsWhitespace(String value) {
        for (int index = 0; index < value.length(); index++) {
            if (Character.isWhitespace(value.charAt(index))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isBlank(char[] password) {
        if (password == null || password.length == 0) {
            return true;
        }
        for (char character : password) {
            if (!Character.isWhitespace(character)) {
                return false;
            }
        }
        return true;
    }
}
