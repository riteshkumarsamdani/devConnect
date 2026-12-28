package com.devconnect.cli;

import com.devconnect.domain.User;
import com.devconnect.dto.UserSummary;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.AuthService;
import com.devconnect.service.UserAdminService;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * Lets an administrator reset another user's password and returns to the caller menu.
 */
public final class ResetPasswordFlow {

    static final String HEADING = "Reset user password";
    static final String USER_ID_PROMPT = "User ID (blank to go back): ";
    static final String NEW_PASSWORD_PROMPT = "New password (hidden): ";
    static final String CONFIRM_PASSWORD_PROMPT = "Confirm new password (hidden): ";
    static final String OWN_PASSWORD_RESET_REFUSED = "Use Change password to update your own password.";

    private final ConsoleIO console;
    private final UserAdminService userAdminService;
    private final AuthService authService;

    public ResetPasswordFlow(ConsoleIO console, UserAdminService userAdminService, AuthService authService) {
        this.console = Objects.requireNonNull(console, "console");
        this.userAdminService = Objects.requireNonNull(userAdminService, "userAdminService");
        this.authService = Objects.requireNonNull(authService, "authService");
    }

    public void run(User signedInUser) {
        console.print(HEADING);
        char[] newPassword = new char[0];
        try {
            List<UserSummary> users = userAdminService.listUsers(signedInUser);
            if (users.isEmpty()) {
                console.print(UserListFlow.EMPTY_MESSAGE);
                console.print("");
                return;
            }
            UserListFlow.printAlignedUsers(console, users);
            OptionalInt userId = readUserId();
            if (userId.isEmpty()) {
                return;
            }
            UserSummary target = findTargetUser(users, userId.getAsInt());
            if (target.id() == signedInUser.id()) {
                console.print(OWN_PASSWORD_RESET_REFUSED);
                console.print("");
                return;
            }
            console.print("User: " + target.fullName() + " (" + target.username() + ")");
            newPassword = PasswordPrompt.readConfirmed(
                    console, NEW_PASSWORD_PROMPT, CONFIRM_PASSWORD_PROMPT, authService::validatePassword);
            UserSummary updated = userAdminService.resetPassword(signedInUser, target.id(), newPassword);
            console.print("Password reset: " + updated.username() + ".");
            console.print("");
        } catch (InputCancel.CancelledInputException cancelled) {
            InputCancel.printCancelled(console);
        } catch (AuthorizationException
                | ValidationException
                | NotFoundException
                | DataAccessException failure) {
            console.print(failure.getMessage());
            console.print("");
        } finally {
            Arrays.fill(newPassword, '\0');
        }
    }

    private OptionalInt readUserId() {
        while (true) {
            String rawChoice = console.readLine(USER_ID_PROMPT);
            if (rawChoice == null || rawChoice.isBlank()) {
                return OptionalInt.empty();
            }
            if (InputCancel.isCancel(rawChoice)) {
                InputCancel.printCancelled(console);
                return OptionalInt.empty();
            }
            try {
                return OptionalInt.of(Integer.parseInt(rawChoice.trim()));
            } catch (NumberFormatException invalidNumber) {
                console.print(ConsoleIO.ENTER_A_NUMBER_MESSAGE);
            }
        }
    }

    private UserSummary findTargetUser(List<UserSummary> users, int userId) {
        return users.stream()
                .filter(user -> user.id() == userId)
                .findFirst()
                .orElseThrow(() -> new NotFoundException("User " + userId + " was not found."));
    }
}
