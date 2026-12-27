package com.devconnect.cli;

import com.devconnect.domain.User;
import com.devconnect.dto.UserSummary;
import com.devconnect.exception.AuthorizationException;
import com.devconnect.exception.DataAccessException;
import com.devconnect.exception.NotFoundException;
import com.devconnect.exception.ValidationException;
import com.devconnect.service.UserAdminService;
import java.util.Locale;
import java.util.Objects;

/**
 * Lets an administrator activate or deactivate a user account and returns to the caller menu.
 */
public final class ActivationFlow {

    static final String HEADING = "Activate or deactivate user";
    static final String USER_ID_PROMPT = "User ID: ";
    static final String DEACTIVATE_PROMPT = "Deactivate this account? (y/n): ";
    static final String ACTIVATE_PROMPT = "Activate this account? (y/n): ";
    static final String INVALID_YES_NO = "Please enter y or n.";
    static final String CANCELLED_MESSAGE = "No changes made.";
    private static final String ACTIVE_LABEL = "Active";
    private static final String DEACTIVATED_LABEL = "Deactivated";

    private final ConsoleIO console;
    private final UserAdminService userAdminService;

    public ActivationFlow(ConsoleIO console, UserAdminService userAdminService) {
        this.console = Objects.requireNonNull(console, "console");
        this.userAdminService = Objects.requireNonNull(userAdminService, "userAdminService");
    }

    public void run(User signedInUser) {
        console.print(HEADING);
        try {
            int userId = console.readInt(USER_ID_PROMPT);
            UserSummary target = findTargetUser(signedInUser, userId);
            console.print("User: " + target.fullName() + " (" + target.username() + ")");
            console.print("Current status: " + statusLabel(target.active()));
            boolean targetActive = !target.active();
            String prompt = target.active() ? DEACTIVATE_PROMPT : ACTIVATE_PROMPT;
            if (!readYesNo(prompt)) {
                console.print(CANCELLED_MESSAGE);
                console.print("");
                return;
            }
            UserSummary updated = userAdminService.setActive(signedInUser, userId, targetActive);
            console.print("Account updated: " + updated.username() + " is now " + statusLabel(updated.active()) + ".");
            console.print("");
        } catch (AuthorizationException
                | ValidationException
                | NotFoundException
                | DataAccessException failure) {
            console.print(failure.getMessage());
            console.print("");
        }
    }

    private UserSummary findTargetUser(User signedInUser, int userId) {
        return userAdminService.listUsers(signedInUser).stream()
                .filter(user -> user.id() == userId)
                .findFirst()
                .orElseThrow(() -> new NotFoundException("User " + userId + " was not found."));
    }

    private boolean readYesNo(String prompt) {
        while (true) {
            String answer = console.readLine(prompt).trim().toLowerCase(Locale.ROOT);
            if (answer.equals("y") || answer.equals("yes")) {
                return true;
            }
            if (answer.equals("n") || answer.equals("no") || answer.isEmpty()) {
                return false;
            }
            console.print(INVALID_YES_NO);
        }
    }

    private static String statusLabel(boolean active) {
        return active ? ACTIVE_LABEL : DEACTIVATED_LABEL;
    }
}
