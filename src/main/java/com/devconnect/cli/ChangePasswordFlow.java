package com.devconnect.cli;

import com.devconnect.domain.User;
import com.devconnect.exception.AuthenticationException;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.AuthService;
import java.util.Arrays;
import java.util.Objects;

/**
 * Lets a signed-in user change their own password and returns to the caller menu.
 */
public final class ChangePasswordFlow {

    static final String HEADING = "Change password";
    static final String SUCCESS_MESSAGE = "Password updated.";
    static final String CURRENT_PASSWORD_PROMPT = "Current password (hidden): ";
    static final String NEW_PASSWORD_PROMPT = "New password (hidden): ";
    static final String CONFIRM_PASSWORD_PROMPT = "Confirm new password (hidden): ";

    private final ConsoleIO console;
    private final AuthService authService;

    public ChangePasswordFlow(ConsoleIO console, AuthService authService) {
        this.console = Objects.requireNonNull(console, "console");
        this.authService = Objects.requireNonNull(authService, "authService");
    }

    public void run(User signedInUser) {
        console.print(HEADING);
        console.print(InputCancel.FLOW_CANCEL_HINT);
        char[] currentPassword = new char[0];
        char[] newPassword = new char[0];
        try {
            currentPassword = PasswordPrompt.readSingle(
                    console, CURRENT_PASSWORD_PROMPT, authService::validatePassword);
            newPassword = PasswordPrompt.readConfirmed(
                    console, NEW_PASSWORD_PROMPT, CONFIRM_PASSWORD_PROMPT, authService::validatePassword);
            authService.changePassword(signedInUser, currentPassword, newPassword);
            console.print(SUCCESS_MESSAGE);
            console.print("");
        } catch (InputCancel.CancelledInputException cancelled) {
            InputCancel.printCancelled(console);
        } catch (AuthorizationException
                | AuthenticationException
                | ValidationException
                | NotFoundException
                | DataAccessException failure) {
            console.print(failure.getMessage());
            console.print("");
        } finally {
            Arrays.fill(currentPassword, '\0');
            Arrays.fill(newPassword, '\0');
        }
    }
}
